package com.example.ui.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CircularImageCropper(
    imageUri: Uri,
    onCropped: (File) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    
    var viewportSizePx by remember { mutableStateOf(0f) }
    var containerWidth by remember { mutableStateOf(0f) }
    var containerHeight by remember { mutableStateOf(0f) }
    
    var isProcessing by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Crop Profile Photo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onCancel, modifier = Modifier.testTag("cropper_cancel")) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            scale = 1f
                            offset = Offset.Zero
                        }
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reset Zoom")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White
                )
            )
        },
        containerColor = Color.Black
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            if (isProcessing) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 3.dp)
                    Text(
                        text = "Cropping & Compressing...",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                // Interactive Area
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coordinates ->
                            containerWidth = coordinates.size.width.toFloat()
                            containerHeight = coordinates.size.height.toFloat()
                            // Viewport is a circle with diameter 80% of the screen width
                            viewportSizePx = containerWidth * 0.8f
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                offset = offset + pan
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    // 1. The original Image with transform modifiers applied
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(imageUri)
                            .build(),
                        contentDescription = "Original Image",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth(0.9f)
                            .aspectRatio(1f)
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y
                            )
                    )

                    // 2. Custom Draw Canvas for circular crop viewport overlay mask
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val canvasWidth = size.width
                        val canvasHeight = size.height
                        val circleRadius = (canvasWidth * 0.8f) / 2f
                        val center = Offset(canvasWidth / 2f, canvasHeight / 2f)

                        // Path representing the full screen area
                        val rectPath = Path().apply {
                            addRect(androidx.compose.ui.geometry.Rect(0f, 0f, canvasWidth, canvasHeight))
                        }
                        // Path representing the circle window
                        val circlePath = Path().apply {
                            addOval(androidx.compose.ui.geometry.Rect(center, circleRadius))
                        }

                        // Clip out the circle so we can paint everything else dark translucent
                        clipPath(circlePath, clipOp = ClipOp.Difference) {
                            drawRect(
                                color = Color.Black.copy(alpha = 0.7f),
                                size = Size(canvasWidth, canvasHeight)
                            )
                        }

                        // Draw a white circle outline
                        drawCircle(
                            color = Color.White,
                            radius = circleRadius,
                            center = center,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx())
                        )
                    }

                    // 3. Helper tip text overlays at bottom
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 80.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "Pinch to Zoom • Drag to Reposition",
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )

                        Button(
                            onClick = {
                                isProcessing = true
                                // Perform high-quality cropping on background thread
                                val displayImageWidth = containerWidth * 0.9f
                                val displayImageHeight = containerWidth * 0.9f
                                
                                coroutineScope.launch {
                                    val croppedFile = withContext(Dispatchers.IO) {
                                        cropCircularBitmap(
                                            context = context,
                                            imageUri = imageUri,
                                            scale = scale,
                                            offset = offset,
                                            viewportSizePx = viewportSizePx,
                                            imageWidthPx = displayImageWidth,
                                            imageHeightPx = displayImageHeight
                                        )
                                    }
                                    isProcessing = false
                                    if (croppedFile != null) {
                                        onCropped(croppedFile)
                                    } else {
                                        // Handle error
                                        onCancel()
                                    }
                                }
                            },
                            shape = RoundedCornerShape(100.dp),
                            modifier = Modifier
                                .height(56.dp)
                                .fillMaxWidth(0.6f)
                                .testTag("cropper_apply_btn"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = "Apply")
                                Text("Crop & Save", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Mathematically precise Circular Cropping & Compression on Android Bitmap.
 */
private fun cropCircularBitmap(
    context: Context,
    imageUri: Uri,
    scale: Float,
    offset: Offset,
    viewportSizePx: Float,
    imageWidthPx: Float,
    imageHeightPx: Float
): File? {
    return try {
        val contentResolver = context.contentResolver
        
        // Load bounds first to keep memory usage safe
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        var input: InputStream? = contentResolver.openInputStream(imageUri)
        BitmapFactory.decodeStream(input, null, options)
        input?.close()

        // Calculate scale down factor if the image is exceptionally large
        var sampleSize = 1
        val maxDimension = 2048
        if (options.outWidth > maxDimension || options.outHeight > maxDimension) {
            val widthScale = options.outWidth / maxDimension
            val heightScale = options.outHeight / maxDimension
            sampleSize = maxOf(widthScale, heightScale)
        }

        // Decode original Bitmap fully with sampling
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
        }
        input = contentResolver.openInputStream(imageUri)
        var originalBitmap = BitmapFactory.decodeStream(input, null, decodeOptions) ?: return null
        input?.close()

        // Adjust dimensions based on downsampling
        val srcWidth = originalBitmap.width.toFloat()
        val srcHeight = originalBitmap.height.toFloat()

        // Output size is fixed to 500x500 pixels for optimal high-quality storage and fast loading
        val cropSize = 500
        val croppedBitmap = Bitmap.createBitmap(cropSize, cropSize, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(croppedBitmap)

        // Fill canvas with transparent background
        canvas.drawColor(android.graphics.Color.TRANSPARENT)

        // Circle clipping path to crop in a perfect circle
        val path = android.graphics.Path().apply {
            addCircle(cropSize / 2f, cropSize / 2f, cropSize / 2f, android.graphics.Path.Direction.CCW)
        }
        canvas.clipPath(path)

        // Translation math: project viewport coordinates (scale, offsets) to cropped canvas
        val matrix = android.graphics.Matrix()
        
        // Multiplier from display coordinate system to cropped canvas pixels
        val multiplier = cropSize.toFloat() / viewportSizePx

        // Effective width/height of the image as rendered on the cropper viewport
        val destScale = (imageWidthPx / srcWidth) * scale * multiplier
        
        // Position of the top-left of the image relative to the center of the viewport
        val destTranslateX = ((viewportSizePx / 2f) - (imageWidthPx / 2f) * scale + offset.x) * multiplier
        val destTranslateY = ((viewportSizePx / 2f) - (imageHeightPx / 2f) * scale + offset.y) * multiplier

        matrix.postScale(destScale, destScale)
        matrix.postTranslate(destTranslateX, destTranslateY)

        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(originalBitmap, matrix, paint)

        // Compress image to 85% JPEG to reduce payload size to ~20-50KB (excellent for uploads)
        val outFile = File(context.filesDir, "profile_pic_${System.currentTimeMillis()}.jpg")
        val outStream = FileOutputStream(outFile)
        croppedBitmap.compress(Bitmap.CompressFormat.JPEG, 85, outStream)
        outStream.flush()
        outStream.close()

        // Cleanup
        originalBitmap.recycle()
        croppedBitmap.recycle()

        outFile
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}
