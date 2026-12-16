package com.greydrive.mobile

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.Locale

private val Bg = Color(0xFF0D1015)
private val Panel = Color(0xFF141922)
private val Line = Color(0xFF263041)
private val Ink = Color(0xFFEAF0F8)
private val Sub = Color(0xFF8D9BB0)
private val Brand = Color(0xFF2F7CF6)
private val Brand2 = Color(0xFF7C5CFF)
private val Danger = Color(0xFFF05252)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Brand, background = Bg, surface = Panel)) {
                GreyDriveApp()
            }
        }
    }
}

@Composable
fun GreyDriveApp() {
    val api = remember { ApiClient("http://10.0.2.2:20020") }
    var loggedIn by rememberSaveable { mutableStateOf(false) }

    if (!loggedIn) {
        LoginScreen(api = api, onLoggedIn = { loggedIn = true })
    } else {
        FileListScreen(
            api = api,
            onLogout = {
                api.token = null
                api.refreshToken = null
                loggedIn = false
            },
        )
    }
}

@Composable
private fun LoginScreen(api: ApiClient, onLoggedIn: () -> Unit) {
    var server by rememberSaveable { mutableStateOf("http://10.0.2.2:20020") }
    var username by rememberSaveable { mutableStateOf("demo") }
    var password by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    var busy by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(Color(0xFF0D1015), Color(0xFF111A2B), Color(0xFF151327)))),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth()
                .background(Panel, RoundedCornerShape(16.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(Brush.linearGradient(listOf(Brand, Brand2)), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text("G", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            Text("GreyDrive", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("登录到你的私有云盘", color = Sub, fontSize = 12.sp)

            OutlinedTextField(
                value = server,
                onValueChange = { server = it },
                label = { Text("服务器地址") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("用户名") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            if (error.isNotBlank()) {
                Text(error, color = Color(0xFFFF8B8B), fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
            }
            Button(
                onClick = {
                    if (server.isBlank() || username.isBlank() || password.isBlank()) {
                        error = "请填写服务器地址、用户名和密码"
                        return@Button
                    }
                    busy = true
                    error = ""
                    api.updateServer(server)
                    scope.launch {
                        try {
                            api.login(username, password)
                            onLoggedIn()
                        } catch (e: Exception) {
                            error = e.message ?: "登录失败"
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Brand),
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text("登录")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FileListScreen(api: ApiClient, onLogout: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var folderId by rememberSaveable { mutableStateOf(0L) }
    var title by rememberSaveable { mutableStateOf("全部文件") }
    var entries by remember { mutableStateOf<List<FileEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var uploading by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    var reload by remember { mutableStateOf(0) }
    val stack = remember { mutableListOf(0L to "全部文件") }

    androidx.compose.runtime.LaunchedEffect(folderId, reload) {
        loading = true
        error = ""
        try {
            entries = api.list(folderId)
        } catch (e: Exception) {
            error = e.message ?: "加载失败"
        } finally {
            loading = false
        }
    }

    BackHandler(enabled = stack.size > 1) {
        stack.removeAt(stack.lastIndex)
        folderId = stack.last().first
        title = stack.last().second
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            uploading = true
            scope.launch {
                try {
                    val name = api.upload(uri, context.contentResolver, "upload.bin")
                    Toast.makeText(context, "已上传：$name", Toast.LENGTH_SHORT).show()
                    reload++
                } catch (e: Exception) {
                    Toast.makeText(context, e.message ?: "上传失败", Toast.LENGTH_LONG).show()
                } finally {
                    uploading = false
                }
            }
        }
    }

    Scaffold(
        containerColor = Bg,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (stack.size > 1) {
                        Text(
                            "←",
                            color = Ink,
                            fontSize = 20.sp,
                            modifier = Modifier
                                .padding(start = 12.dp)
                                .clickable {
                                    stack.removeAt(stack.lastIndex)
                                    folderId = stack.last().first
                                    title = stack.last().second
                                },
                        )
                    }
                },
                title = { Text(title, color = Ink, fontSize = 16.sp) },
                actions = {
                    Text(
                        "退出",
                        color = Danger,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .padding(end = 16.dp)
                            .clickable { onLogout() },
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Panel),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { picker.launch(arrayOf("*/*")) },
                containerColor = Brand,
                contentColor = Color.White,
            ) {
                if (uploading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text("+", fontSize = 22.sp)
                }
            }
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Panel)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (uploading) "正在上传…" else "传输就绪", color = Sub, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                Text("${entries.size} 项", color = Sub, fontSize = 12.sp)
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                loading -> CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = Brand,
                )
                error.isNotBlank() -> Text(
                    error,
                    color = Color(0xFFFF8B8B),
                    fontSize = 13.sp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                )
                entries.isEmpty() -> Text(
                    "这个文件夹还是空的",
                    color = Sub,
                    fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(entries, key = { "${it.folder}:${it.id}" }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (item.folder) {
                                        stack.add(item.id to item.name)
                                        folderId = item.id
                                        title = item.name
                                    } else {
                                        Toast.makeText(context, "下载功能下一步接入", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(
                                        if (item.folder) Brand2.copy(alpha = 0.15f) else Brand.copy(alpha = 0.15f),
                                        RoundedCornerShape(9.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (item.folder) "DIR" else "FILE",
                                    color = if (item.folder) Brand2 else Brand,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 12.dp),
                            ) {
                                Text(item.name, color = Ink, fontSize = 14.sp)
                                Text(
                                    "${if (item.folder) "文件夹" else formatSize(item.size)}  ·  ${item.updatedAt ?: "—"}",
                                    color = Sub,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Line.copy(alpha = 0.5f)))
                    }
                }
            }
        }
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "—"
    var value = bytes.toDouble()
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var index = 0
    while (value >= 1024 && index < units.lastIndex) {
        value /= 1024
        index++
    }
    return String.format(Locale.US, "%.1f %s", value, units[index])
}
