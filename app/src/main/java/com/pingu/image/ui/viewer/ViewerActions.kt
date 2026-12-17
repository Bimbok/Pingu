package com.pingu.image.ui.viewer

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.pingu.image.data.repository.OverwriteImageResult
import kotlinx.coroutines.launch

@Composable
internal fun rememberImageDeleteRequester(
    context: Context,
    onDeleted: (Uri) -> Unit
): (Uri) -> Unit {
    var pendingDeleteUri by remember { mutableStateOf<Uri?>(null) }

    val deleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val uriToDelete = pendingDeleteUri
        pendingDeleteUri = null
        if (result.resultCode == Activity.RESULT_OK && uriToDelete != null) {
            if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
                try {
                    if (context.contentResolver.delete(uriToDelete, null, null) > 0) {
                        onDeleted(uriToDelete)
                    } else {
                        Toast.makeText(context, "Could not delete image", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Throwable) {
                    Toast.makeText(context, "Could not delete image", Toast.LENGTH_SHORT).show()
                }
            } else {
                onDeleted(uriToDelete)
            }
        }
    }

    return remember(context, onDeleted) {
        { uri ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    val pendingIntent = MediaStore.createDeleteRequest(
                        context.contentResolver,
                        listOf(uri)
                    )
                    pendingDeleteUri = uri
                    deleteLauncher.launch(
                        IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                    )
                } catch (_: Throwable) {
                    Toast.makeText(context, "Cannot delete this image", Toast.LENGTH_SHORT).show()
                }
            } else {
                try {
                    if (context.contentResolver.delete(uri, null, null) > 0) {
                        onDeleted(uri)
                    } else {
                        Toast.makeText(context, "Could not delete image", Toast.LENGTH_SHORT).show()
                    }
                } catch (securityException: SecurityException) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        securityException is RecoverableSecurityException
                    ) {
                        pendingDeleteUri = uri
                        deleteLauncher.launch(
                            IntentSenderRequest.Builder(
                                securityException.userAction.actionIntent.intentSender
                            ).build()
                        )
                    } else {
                        Toast.makeText(context, "Permission denied to delete image", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Throwable) {
                    Toast.makeText(context, "Cannot delete this image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

@Composable
internal fun rememberImageOverwriteRequester(
    onRequestOverwrite: suspend () -> OverwriteImageResult,
    onError: (String) -> Unit
): () -> Unit {
    val scope = rememberCoroutineScope()

    val overwriteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            scope.launch {
                val retryResult = onRequestOverwrite()
                if (retryResult is OverwriteImageResult.Failure) {
                    onError(retryResult.message)
                } else if (retryResult is OverwriteImageResult.RequiresPermission) {
                    onError("Write permission was not granted")
                }
            }
        }
    }

    return remember(onRequestOverwrite, onError) {
        {
            scope.launch {
                when (val outcome = onRequestOverwrite()) {
                    is OverwriteImageResult.Success -> Unit
                    is OverwriteImageResult.RequiresPermission -> {
                        try {
                            overwriteLauncher.launch(
                                IntentSenderRequest.Builder(outcome.intentSender).build()
                            )
                        } catch (_: Throwable) {
                            onError("Cannot request write permission for this image")
                        }
                    }
                    is OverwriteImageResult.Failure -> onError(outcome.message)
                }
            }
        }
    }
}

internal fun launchImageAction(
    context: Context,
    uri: Uri,
    mimeType: String,
    action: String,
    chooserTitle: String,
    errorMessage: String
) {
    try {
        val intent = Intent(action).apply {
            if (action == Intent.ACTION_SEND) {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
            } else {
                setDataAndType(uri, mimeType)
                putExtra("mimeType", mimeType)
            }
            clipData = ClipData.newRawUri("image", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    } catch (_: Throwable) {
        Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
    }
}
