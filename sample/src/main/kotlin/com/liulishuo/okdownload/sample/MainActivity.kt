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

package com.liulishuo.okdownload.sample

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.sample.demo.BunchDownloadScreen
import com.liulishuo.okdownload.sample.demo.ContentUriScreen
import com.liulishuo.okdownload.sample.demo.EachBlockProgressScreen
import com.liulishuo.okdownload.sample.demo.NotificationScreen
import com.liulishuo.okdownload.sample.demo.QueueDownloadScreen
import com.liulishuo.okdownload.sample.demo.SingleDownloadScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Util.enableConsoleLog()
        setContent {
            DemoTheme {
                DemoApp()
            }
        }
    }
}

/** Every demo shown on the home list. */
enum class Demo(@param:StringRes val title: Int, @param:StringRes val desc: Int) {
    Single(R.string.single_download_title, R.string.single_download_desc),
    EachBlockProgress(R.string.each_block_progress_title, R.string.each_block_progress_desc),
    Queue(R.string.queue_download_title, R.string.queue_download_desc),
    Bunch(R.string.bunch_download_title, R.string.bunch_download_desc),
    ContentUri(R.string.title_content_uri, R.string.content_uri_desc),
    Notification(R.string.title_notification, R.string.notification_desc),
}

@Composable
private fun DemoApp() {
    var current by rememberSaveable { mutableStateOf<String?>(null) }
    val demo = current?.let(Demo::valueOf)
    if (demo == null) {
        HomeScreen(onOpen = { current = it.name })
        return
    }

    // Each demo page gets its own ViewModelStore: it survives configuration changes and is
    // cleared (cancelling the page's downloads) once the user navigates back.
    val stores: DemoViewModelStores = viewModel()
    val onBack = {
        current = null
        stores.clear(demo)
    }
    BackHandler(onBack = onBack)
    CompositionLocalProvider(LocalViewModelStoreOwner provides stores.ownerOf(demo)) {
        when (demo) {
            Demo.Single -> SingleDownloadScreen(onBack)
            Demo.EachBlockProgress -> EachBlockProgressScreen(onBack)
            Demo.Queue -> QueueDownloadScreen(onBack)
            Demo.Bunch -> BunchDownloadScreen(onBack)
            Demo.ContentUri -> ContentUriScreen(onBack)
            Demo.Notification -> NotificationScreen(onBack)
        }
    }
}

/** Holds one [ViewModelStore] per demo page, scoped to the activity's ViewModelStore. */
class DemoViewModelStores : ViewModel() {
    private val owners = mutableMapOf<Demo, ViewModelStoreOwner>()

    fun ownerOf(demo: Demo): ViewModelStoreOwner = owners.getOrPut(demo) {
        val store = ViewModelStore()
        object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = store
        }
    }

    fun clear(demo: Demo) {
        owners.remove(demo)?.viewModelStore?.clear()
    }

    override fun onCleared() {
        owners.values.forEach { it.viewModelStore.clear() }
        owners.clear()
    }
}

@Composable
private fun DemoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(),
        content = content,
    )
}
