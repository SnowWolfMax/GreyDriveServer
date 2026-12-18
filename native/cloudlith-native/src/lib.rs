//! Optional native acceleration for CloudLith.
//!
//! Everything here is a pure function over file paths, so the JVM never has to
//! copy large buffers across the JNI boundary. Any error or panic is reported
//! as `false`, and the Java layer falls back to Thumbnailator.

use std::fs::File;
use std::io::{BufWriter, Read, Write};
use std::panic;
use std::path::Path;
use std::ptr;

use image::codecs::jpeg::JpegEncoder;
use image::{ImageReader, Limits};
use jni::objects::{JClass, JString};
use jni::sys::{jboolean, jint, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use ring::digest::{Context, SHA256};

/// `com.cloudlith.nativebridge.NativeImage.thumbnail(String, String, int)`
#[no_mangle]
pub extern "system" fn Java_com_cloudlith_nativebridge_NativeImage_thumbnail(
    mut env: JNIEnv,
    _class: JClass,
    source: JString,
    target: JString,
    edge: jint,
) -> jboolean {
    let source: String = match env.get_string(&source) {
        Ok(value) => value.into(),
        Err(_) => return JNI_FALSE,
    };
    let target: String = match env.get_string(&target) {
        Ok(value) => value.into(),
        Err(_) => return JNI_FALSE,
    };
    // A panic must never unwind into the JVM.
    let result = panic::catch_unwind(|| make_thumbnail(&source, &target, edge));
    match result {
        Ok(Ok(())) => JNI_TRUE,
        _ => JNI_FALSE,
    }
}

fn make_thumbnail(source: &str, target: &str, edge: jint) -> Result<(), Box<dyn std::error::Error>> {
    let edge = edge.clamp(64, 2048) as u32;

    // Bound untrusted input: refuse decompression bombs instead of exhausting the server.
    let mut limits = Limits::default();
    limits.max_image_width = Some(16_384);
    limits.max_image_height = Some(16_384);
    limits.max_alloc = Some(256 * 1024 * 1024);

    let mut reader = ImageReader::open(source)?.with_guessed_format()?;
    reader.limits(limits);
    let image = reader.decode()?;

    // Keep the aspect ratio and fit inside edge x edge. `thumbnail` uses a fast
    // box filter, which is the right trade-off for cached UI previews.
    let thumbnail = image.thumbnail(edge, edge).to_rgb8();
    let (width, height) = thumbnail.dimensions();

    let file = File::create(target)?;
    let mut writer = BufWriter::new(file);
    let mut encoder = JpegEncoder::new_with_quality(&mut writer, 85);
    encoder.encode(
        thumbnail.as_raw(),
        width,
        height,
        image::ExtendedColorType::Rgb8,
    )?;
    writer.flush()?;
    Ok(())
}

const IO_BUFFER: usize = 1024 * 1024;

fn to_hex(bytes: &[u8]) -> String {
    const HEX: &[u8; 16] = b"0123456789abcdef";
    let mut out = String::with_capacity(bytes.len() * 2);
    for byte in bytes {
        out.push(HEX[(byte >> 4) as usize] as char);
        out.push(HEX[(byte & 0x0f) as usize] as char);
    }
    out
}

/// Concatenates `dir/0.part` ... `dir/(count-1).part` into `target` and returns
/// the SHA-256 of the merged content. Uses one fixed 1 MB buffer, so the JVM
/// never has to allocate a large array or keep the whole file in heap.
fn merge_chunks(dir: &str, count: i32, target: &str) -> Result<String, String> {
    if count <= 0 {
        return Err("chunk count must be positive".to_string());
    }
    let dir = Path::new(dir);
    let mut out = File::create(target).map_err(|e| e.to_string())?;
    let mut hasher = Context::new(&SHA256);
    let mut buffer = vec![0u8; IO_BUFFER];
    for index in 0..count {
        let path = dir.join(format!("{index}.part"));
        let mut chunk = File::open(&path).map_err(|e| format!("{}: {e}", path.display()))?;
        loop {
            let read = chunk.read(&mut buffer).map_err(|e| e.to_string())?;
            if read == 0 {
                break;
            }
            out.write_all(&buffer[..read]).map_err(|e| e.to_string())?;
            hasher.update(&buffer[..read]);
        }
    }
    out.flush().map_err(|e| e.to_string())?;
    let digest = hasher.finish();
    Ok(to_hex(digest.as_ref()))
}

/// `com.cloudlith.nativebridge.NativeMerge.mergeChunks(String, int, String)`
#[no_mangle]
pub extern "system" fn Java_com_cloudlith_nativebridge_NativeMerge_mergeChunks(
    mut env: JNIEnv,
    _class: JClass,
    dir: JString,
    count: jint,
    target: JString,
) -> jstring {
    let dir: String = match env.get_string(&dir) {
        Ok(value) => value.into(),
        Err(_) => return ptr::null_mut(),
    };
    let target: String = match env.get_string(&target) {
        Ok(value) => value.into(),
        Err(_) => return ptr::null_mut(),
    };
    match panic::catch_unwind(|| merge_chunks(&dir, count, &target)) {
        Ok(Ok(hash)) => env
            .new_string(hash)
            .map(|value| value.into_raw())
            .unwrap_or(ptr::null_mut()),
        _ => ptr::null_mut(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn merges_chunks_in_order() {
        let dir = std::env::temp_dir().join("cloudlith-native-merge");
        let _ = std::fs::remove_dir_all(&dir);
        std::fs::create_dir_all(&dir).unwrap();
        std::fs::write(dir.join("0.part"), b"ab").unwrap();
        std::fs::write(dir.join("1.part"), b"c").unwrap();
        let target = dir.join("merged.bin");
        let hash = merge_chunks(dir.to_str().unwrap(), 2, target.to_str().unwrap()).unwrap();
        assert_eq!(std::fs::read(&target).unwrap(), b"abc");
        assert_eq!(
            hash,
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        );
        let _ = std::fs::remove_dir_all(&dir);
    }
}
