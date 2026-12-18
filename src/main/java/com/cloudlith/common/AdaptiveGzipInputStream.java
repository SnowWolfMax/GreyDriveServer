package com.cloudlith.common;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/**
 * 自适应 gzip 流。
 *
 * <p>按块评估压缩收益，只把收益控制在整体预算内的块交给 Deflater 压缩，其余数据以 Deflate 存储块输出；
 * 整段数据仍是一个标准 gzip 成员，客户端可正常解码，且全程固定缓冲、不把文件读入内存。</p>
 */
final class AdaptiveGzipInputStream extends InputStream {

    private static final byte[] HEADER = {
            0x1f, (byte) 0x8b, 8, 0, 0, 0, 0, 0, 0, (byte) 0xff
    };
    private static final int MAX_BLOCK = 65535;
    private static final int BUDGET_DIVISOR = 5;
    private static final int MODE_COMPRESS = 0;
    private static final int MODE_STORED = 1;
    private static final int MODE_DONE = 2;

    private final InputStream in;
    private final long total;
    private final long budget;
    private final int chunkSize;
    private final byte[] chunk;
    private final CRC32 crc = new CRC32();
    private Deflater deflater;
    private int mode = MODE_COMPRESS;
    private byte[] storedBuffer;
    private byte[] out;
    private int outPos;
    private int outLen;
    private long totalIn;
    private long saved;
    private boolean inEof;
    private boolean finished;
    private boolean closed;

    AdaptiveGzipInputStream(InputStream in, long total, int level) {
        this.in = in;
        this.total = Math.max(0, total);
        this.budget = this.total / BUDGET_DIVISOR;
        this.chunkSize = (int) Math.max(1, Math.min(MAX_BLOCK, this.total / BUDGET_DIVISOR));
        this.chunk = new byte[chunkSize];
        this.deflater = new Deflater(clamp(level, 1, 9), true);
        this.out = HEADER;
        this.outPos = 0;
        this.outLen = HEADER.length;
    }

    @Override
    public int read() throws IOException {
        if (!ensureData()) {
            return -1;
        }
        return out[outPos++] & 0xff;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        if (b == null) {
            throw new NullPointerException();
        }
        if (off < 0 || len < 0 || len > b.length - off) {
            throw new IndexOutOfBoundsException();
        }
        if (len == 0) {
            return 0;
        }
        if (!ensureData()) {
            return -1;
        }
        int count = Math.min(len, outLen - outPos);
        System.arraycopy(out, outPos, b, off, count);
        outPos += count;
        return count;
    }

    private boolean ensureData() throws IOException {
        while (outPos >= outLen) {
            if (finished) {
                return false;
            }
            fillNext();
        }
        return true;
    }

    private void fillNext() throws IOException {
        if (mode == MODE_STORED) {
            readStored();
        } else if (mode == MODE_COMPRESS) {
            readCompressed();
        } else {
            finished = true;
        }
    }

    private void readCompressed() throws IOException {
        int count = readFully(chunk);
        if (count <= 0) {
            finishDecompress();
            return;
        }
        crc.update(chunk, 0, count);
        totalIn += count;
        if (saved < budget) {
            byte[] pending = deflateChunk(count);
            long gain = (long) count - pending.length;
            if (gain > 0 && saved + gain <= budget) {
                saved += gain;
                emit(pending);
                return;
            }
        }
        endDeflater();
        mode = MODE_STORED;
        emit(storedBlock(chunk, count));
    }

    private void readStored() throws IOException {
        if (storedBuffer == null) {
            storedBuffer = new byte[MAX_BLOCK];
        }
        int count = readFully(storedBuffer);
        if (count <= 0) {
            finishDecompress();
            return;
        }
        crc.update(storedBuffer, 0, count);
        totalIn += count;
        emit(storedBlock(storedBuffer, count));
    }

    private int readFully(byte[] buffer) throws IOException {
        if (inEof) {
            return 0;
        }
        int read = 0;
        while (read < buffer.length) {
            int n = in.read(buffer, read, buffer.length - read);
            if (n == -1) {
                inEof = true;
                break;
            }
            read += n;
        }
        return read;
    }

    private byte[] deflateChunk(int len) {
        deflater.setInput(chunk, 0, len);
        ByteArrayOutputStream pending = new ByteArrayOutputStream(Math.max(64, len / 2));
        byte[] buffer = new byte[8192];
        int written;
        do {
            written = deflater.deflate(buffer, 0, buffer.length, Deflater.SYNC_FLUSH);
            if (written > 0) {
                pending.write(buffer, 0, written);
            }
        } while (written > 0);
        return pending.toByteArray();
    }

    private static byte[] storedBlock(byte[] data, int len) {
        byte[] block = new byte[5 + len];
        block[0] = 0x00;
        block[1] = (byte) (len & 0xff);
        block[2] = (byte) ((len >>> 8) & 0xff);
        int nlen = (~len) & 0xffff;
        block[3] = (byte) (nlen & 0xff);
        block[4] = (byte) ((nlen >>> 8) & 0xff);
        System.arraycopy(data, 0, block, 5, len);
        return block;
    }

    private void finishDecompress() {
        endDeflater();
        byte[] tail = new byte[5 + 8];
        tail[0] = 0x01;
        tail[1] = 0;
        tail[2] = 0;
        tail[3] = (byte) 0xff;
        tail[4] = (byte) 0xff;
        long crcValue = crc.getValue();
        long size = totalIn & 0xffffffffL;
        tail[5] = (byte) (crcValue & 0xff);
        tail[6] = (byte) ((crcValue >>> 8) & 0xff);
        tail[7] = (byte) ((crcValue >>> 16) & 0xff);
        tail[8] = (byte) ((crcValue >>> 24) & 0xff);
        tail[9] = (byte) (size & 0xff);
        tail[10] = (byte) ((size >>> 8) & 0xff);
        tail[11] = (byte) ((size >>> 16) & 0xff);
        tail[12] = (byte) ((size >>> 24) & 0xff);
        mode = MODE_DONE;
        finished = true;
        emit(tail);
    }

    private void emit(byte[] data) {
        out = data;
        outPos = 0;
        outLen = data.length;
    }

    private void endDeflater() {
        if (deflater != null) {
            deflater.end();
            deflater = null;
        }
    }

    @Override
    public void close() throws IOException {
        if (closed) {
            return;
        }
        closed = true;
        endDeflater();
        in.close();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
