/*
 * Copyright (c) 2017 LingoChamp Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.liulishuo.okdownload.sample.demo

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liulishuo.okdownload.sample.R
import com.liulishuo.okdownload.sample.notification.NotificationDownload
import com.liulishuo.okdownload.sample.ui.DemoScaffold
import com.liulishuo.okdownload.sample.ui.DemoTheme
import kotlinx.coroutines.launch

/** On this demo we will show you simple case to use notification with okdownload. */
@Composable
fun NotificationScreen(onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val running by NotificationDownload.running.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { NotificationDownload.refresh(context) }

    val requestPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            scope.launch {
                snackbarHostState.showSnackbar("Notification permission denied, progress won't be shown")
            }
        }
        NotificationDownload.start(context)
    }

    NotificationContent(
        running = running,
        onButtonClick = {
            when {
                running -> NotificationDownload.cancel(context)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) != PackageManager.PERMISSION_GRANTED ->
                    requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> NotificationDownload.start(context)
            }
        },
        snackbarHostState = snackbarHostState,
        onBack = onBack,
    )
}

/** Stateless UI of [NotificationScreen], shared by the real page and the previews. */
@Composable
private fun NotificationContent(
    running: Boolean,
    onButtonClick: () -> Unit,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
) {
    DemoScaffold(
        title = stringResource(R.string.title_notification),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "The download keeps running and showing its progress on the notification even " +
                    "after you leave this page. Cancel it here or through the notification action.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Button(onClick = onButtonClick, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (running) R.string.cancel else R.string.start))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun NotificationPreview() {
    DemoTheme {
        NotificationContent(
            running = false,
            onButtonClick = {},
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
        )
    }
}
