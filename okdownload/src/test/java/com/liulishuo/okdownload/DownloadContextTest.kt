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


package com.liulishuo.okdownload

import android.content.ContentResolver
import android.net.Uri
import android.os.Handler
import com.liulishuo.okdownload.TestUtils.mockOkDownload
import com.liulishuo.okdownload.core.Util
import com.liulishuo.okdownload.core.cause.EndCause
import com.liulishuo.okdownload.core.listener.DownloadListenerBunch
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DownloadContextTest {

    @Mock
    private lateinit var listener: DownloadListener

    @Mock
    private lateinit var queueListener: DownloadContextListener

    private lateinit var context: DownloadContext
    private lateinit var tasks: Array<DownloadTask>

    private lateinit var builder: DownloadContext.Builder
    private lateinit var queueSet: DownloadContext.QueueSet

    private val filePath = "./exist-file"

    companion object {
        @BeforeClass
        @JvmStatic
        fun setupClass() {
            Util.logger = mock<Util.Logger>()
        }

        private val runImmediately: (org.mockito.invocation.InvocationOnMock) -> Any? = {
            val runnable: Runnable = it.getArgument(0)
            runnable.run()
            null
        }
    }

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        tasks = arrayOf(mock(), mock(), mock())

        queueSet = DownloadContext.QueueSet()
        context = spy(DownloadContext(tasks, queueListener, queueSet))
        builder = spy(DownloadContext.Builder(queueSet))
    }

    @After
    fun tearDown() {
        val file = File(filePath)
        if (file.exists()) {
            file.delete()
        }
    }

    @Test
    fun startOnSerial() {
        doNothing().whenever(context).start(eq(listener), any())
        context.startOnSerial(listener)
        verify(context).start(eq(listener), eq(true))
    }

    @Test
    fun startOnParallel() {
        doNothing().whenever(context).start(eq(listener), any())
        context.startOnParallel(listener)
        verify(context).start(eq(listener), eq(false))
    }

    @Test
    fun start_serialNonStartedCallbackToUI() {
        mockOkDownload()

        val tasks = arrayOf(
            spy(DownloadTask.Builder("url1", "path", "filename1").build()),
            spy(DownloadTask.Builder("url2", "path", "filename1").build())
        )
        var task = tasks[0]
        whenever(task.isAutoCallbackToUIThread).thenReturn(true)
        task = tasks[1]
        whenever(task.isAutoCallbackToUIThread).thenReturn(false)

        val handler: Handler = mock()
        whenever(handler.post(any())).thenAnswer(runImmediately)

        context = spy(DownloadContext(tasks, queueListener, queueSet, handler))
        doAnswer(runImmediately).whenever(context).executeOnSerialExecutor(any())
        doNothing().whenever(tasks[0]).execute(any())
        doNothing().whenever(tasks[1]).execute(any())
        whenever(context.isStarted).thenReturn(false)
        context.start(listener, true)

        verify(context).executeOnSerialExecutor(any())
        verify(tasks[0], never()).execute(any())
        verify(tasks[1], never()).execute(any())
        verify(handler).post(any())
        verify(queueListener).queueEnd(eq(context))
    }

    @Test
    fun start_serialNonStartedCallbackDirectly() {
        mockOkDownload()

        val tasks = arrayOf(
            spy(DownloadTask.Builder("url1", "path", "filename1").build()),
            spy(DownloadTask.Builder("url2", "path", "filename1").build())
        )
        var task = tasks[0]
        whenever(task.isAutoCallbackToUIThread).thenReturn(true)
        task = tasks[1]
        whenever(task.isAutoCallbackToUIThread).thenReturn(false)

        val handler: Handler = mock()
        whenever(handler.post(any())).thenAnswer(runImmediately)

        context = spy(DownloadContext(tasks, queueListener, queueSet, handler))
        doAnswer(runImmediately).whenever(context).executeOnSerialExecutor(any())
        doNothing().whenever(tasks[0]).execute(any())
        doNothing().whenever(tasks[1]).execute(any())

        whenever(context.isStarted).thenReturn(true, false)
        context.start(listener, true)
        verify(context).executeOnSerialExecutor(any())
        verify(tasks[0]).execute(any())
        verify(tasks[1], never()).execute(any())
        verify(handler, never()).post(any())
        verify(queueListener).queueEnd(eq(context))
    }

    @Test
    fun start_withoutQueueListener() {
        mockOkDownload()

        // without queue listener
        val tasks = arrayOf(
            spy(DownloadTask.Builder("url1", "path", "filename1").build()),
            spy(DownloadTask.Builder("url2", "path", "filename1").build())
        )

        context = spy(DownloadContext(tasks, null, queueSet))
        doAnswer(runImmediately).whenever(context).executeOnSerialExecutor(any())
        doNothing().whenever(tasks[0]).execute(any())
        doNothing().whenever(tasks[1]).execute(any())

        assertThat(context.isStarted).isFalse()
        context.start(listener, true)
        verify(context).executeOnSerialExecutor(any())
        verify(tasks[0]).execute(any())
        verify(tasks[1]).execute(any())

        assertThat(context.isStarted).isTrue()

        context.start(listener, false)

        val dispatcher = OkDownload.with().downloadDispatcher
        verify(dispatcher).enqueue(tasks)

        assertThat(tasks[0].listener).isEqualTo(listener)
        assertThat(tasks[1].listener).isEqualTo(listener)
    }

    @Test
    fun start_withQueueListener() {
        mockOkDownload()

        // with queue listener
        val tasks = arrayOf(
            DownloadTask.Builder("url1", "path", "filename1").build(),
            DownloadTask.Builder("url2", "path", "filename1").build()
        )

        context = spy(DownloadContext(tasks, queueListener, queueSet))
        doNothing().whenever(context).executeOnSerialExecutor(any())
        context.start(listener, false)

        val dispatcher = OkDownload.with().downloadDispatcher
        verify(dispatcher).enqueue(tasks)

        assertThat(tasks[0].listener).isEqualTo(tasks[1].listener)
        val taskListener = tasks[0].listener
        assertThat(taskListener).isExactlyInstanceOf(DownloadListenerBunch::class.java)
        assertThat((taskListener as DownloadListenerBunch).contain(listener)).isTrue()
        // provided listener must callback before queue-attached-listener.
        assertThat(taskListener.indexOf(listener)).isZero()
    }

    @Test
    fun stop() {
        context.isStarted = true
        context.stop()
        assertThat(context.isStarted).isFalse()

        verify(OkDownload.with().downloadDispatcher).cancel(tasks)
    }

    @Test
    fun builder_bindSetTask() {
        val mockTask: DownloadTask = mock()
        builder.bindSetTask(mockTask)
        assertThat(builder.boundTaskList).containsExactly(mockTask)
    }

    @Test
    fun setListener() {
        val listener: DownloadContextListener = mock()
        builder.setListener(listener)
        val context = builder.build()
        assertThat(context.contextListener).isEqualTo(listener)
    }

    @Test(expected = IllegalArgumentException::class)
    fun builder_bind_noSetUri() {
        builder.bind("url")
    }

    @Test
    fun builder_bind() {
        mockOkDownload()

        val url = "url"
        val uri: Uri = mock()
        whenever(uri.scheme).thenReturn(ContentResolver.SCHEME_FILE)
        whenever(uri.path).thenReturn("")
        queueSet.setParentPathUri(uri)
        assertThat(queueSet.dirUri).isEqualTo(uri)
        builder.bind(url)
        val addedTask = builder.boundTaskList[0]
        assertThat(addedTask.url).isEqualTo(url)
        assertThat(addedTask.uri).isEqualTo(uri)

        val taskBuilder: DownloadTask.Builder = mock()

        val headerMap: HashMap<String, List<String>> = mock()
        queueSet.headerMapFields = headerMap
        builder.bind(taskBuilder)
        verify(taskBuilder).setHeaderMapFields(headerMap)

        val readBufferSize = 1
        queueSet.setReadBufferSize(readBufferSize)
        assertThat(queueSet.readBufferSize).isEqualTo(readBufferSize)
        builder.bind(taskBuilder)
        verify(taskBuilder).setReadBufferSize(eq(readBufferSize))

        val flushBufferSize = 2
        queueSet.setFlushBufferSize(flushBufferSize)
        assertThat(queueSet.flushBufferSize).isEqualTo(flushBufferSize)
        builder.bind(taskBuilder)
        verify(taskBuilder).setFlushBufferSize(eq(flushBufferSize))

        val syncBufferSize = 3
        queueSet.setSyncBufferSize(syncBufferSize)
        assertThat(queueSet.syncBufferSize).isEqualTo(syncBufferSize)
        builder.bind(taskBuilder)
        verify(taskBuilder).setSyncBufferSize(eq(syncBufferSize))

        val syncBufferIntervalMillis = 4
        queueSet.setSyncBufferIntervalMillis(syncBufferIntervalMillis)
        assertThat(queueSet.syncBufferIntervalMillis).isEqualTo(syncBufferIntervalMillis)
        builder.bind(taskBuilder)
        verify(taskBuilder).setSyncBufferIntervalMillis(eq(syncBufferIntervalMillis))

        val autoCallbackToUIThread = false
        queueSet.setAutoCallbackToUIThread(autoCallbackToUIThread)
        assertThat(queueSet.isAutoCallbackToUIThread).isEqualTo(autoCallbackToUIThread)
        builder.bind(taskBuilder)
        verify(taskBuilder).setAutoCallbackToUIThread(eq(autoCallbackToUIThread))

        val minIntervalMillisCallbackProgress = 5
        queueSet.setMinIntervalMillisCallbackProcess(minIntervalMillisCallbackProgress)
        assertThat(queueSet.minIntervalMillisCallbackProcess)
            .isEqualTo(minIntervalMillisCallbackProgress)
        builder.bind(taskBuilder)
        verify(taskBuilder)
            .setMinIntervalMillisCallbackProcess(eq(minIntervalMillisCallbackProgress))

        val tag: Any = mock()
        queueSet.setTag(tag)
        assertThat(queueSet.tag).isEqualTo(tag)
        val task: DownloadTask = mock()
        doReturn(task).whenever(taskBuilder).build()
        builder.bind(taskBuilder)
        verify(task).tag = tag

        queueSet.setPassIfAlreadyCompleted(true)
        assertThat(queueSet.isPassIfAlreadyCompleted).isTrue()
        builder.bind(taskBuilder)
        verify(taskBuilder).setPassIfAlreadyCompleted(eq(true))

        queueSet.setWifiRequired(true)
        assertThat(queueSet.isWifiRequired).isTrue()
        builder.bind(taskBuilder)
        verify(taskBuilder).setWifiRequired(eq(true))

        queueSet.commit()
    }

    @Test(expected = IllegalArgumentException::class)
    fun setParentFile() {
        val parentPath = "./parent"
        val parentPathFile = File(parentPath)

        queueSet.setParentPath(parentPath)
        assertThat(queueSet.dirUri!!.path).isEqualTo(parentPathFile.absolutePath)

        queueSet.setParentPathFile(parentPathFile)
        assertThat(queueSet.dirUri!!.path).isEqualTo(parentPathFile.absolutePath)

        val file = File(filePath)
        file.createNewFile()
        queueSet.setParentPathFile(file)
    }

    @Test
    fun unbind() {
        val mockTask: DownloadTask = mock()
        val id = 1
        whenever(mockTask.id).thenReturn(id)
        builder.boundTaskList.add(mockTask)
        builder.unbind(id)
        assertThat(builder.boundTaskList).isEmpty()

        builder.boundTaskList.add(mockTask)
        builder.unbind(mockTask)
        assertThat(builder.boundTaskList).isEmpty()
    }

    @Test
    fun replaceTask() {
        val oldTask = tasks[0]
        val newTask: DownloadTask = mock()

        context.alter().replaceTask(oldTask, newTask)

        assertThat(tasks[0]).isEqualTo(newTask)
    }

    @Test
    fun queueAttachListener() {
        val contextListener: DownloadContextListener = mock()
        val attachListener = DownloadContext.QueueAttachListener(context, contextListener, 2)

        val task1: DownloadTask = mock()
        val task2: DownloadTask = mock()
        attachListener.taskStart(task1)
        attachListener.taskStart(task2)

        val endCause: EndCause = mock()
        val realCause: Exception = mock()

        attachListener.taskEnd(task1, endCause, realCause)
        verify(contextListener).taskEnd(eq(context), eq(task1), eq(endCause), eq(realCause), eq(1))
        verify(contextListener, never()).queueEnd(eq(context))

        attachListener.taskEnd(task2, endCause, realCause)
        verify(contextListener).taskEnd(eq(context), eq(task2), eq(endCause), eq(realCause), eq(0))
        verify(contextListener).queueEnd(eq(context))
    }
}
