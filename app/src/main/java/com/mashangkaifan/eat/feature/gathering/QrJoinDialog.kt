package com.mashangkaifan.eat.feature.gathering

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
fun QrJoinDialog(onCode: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }
    AlertDialog(onDismissRequest=onDismiss, title={ Text("扫码加入聚会") },
        text={
            if (granted) CameraPreview(onCode, Modifier.fillMaxWidth().height(320.dp))
            else Text("未获得相机权限，可关闭此窗口后手动输入邀请码。")
        },
        confirmButton={ TextButton(onClick=onDismiss) { Text("关闭") } })
}

@Composable
private fun CameraPreview(onCode: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val future = remember { ProcessCameraProvider.getInstance(context) }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var failed by remember { mutableStateOf(false) }
    if (failed) { Text("当前设备无法打开相机，可关闭此窗口后手动输入邀请码。"); return }
    DisposableEffect(Unit) { onDispose { provider?.unbindAll() } }
    AndroidView(modifier=modifier, factory={ viewContext ->
        val previewView = PreviewView(viewContext)
        future.addListener({
            val cameraProvider = future.get(); provider = cameraProvider
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(ContextCompat.getMainExecutor(context), QrCodeAnalyzer { code ->
                cameraProvider.unbindAll(); onCode(code)
            })
            runCatching {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }.onFailure { failed = true }
        }, ContextCompat.getMainExecutor(context))
        previewView
    })
}
