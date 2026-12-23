package com.freevibe.service

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Lets WorkManager start the queued download itself, with a worker that only says it ran. */
@RunWith(RobolectricTestRunner::class)
class AuraOriginalsDownloaderWorkTest {

    @Test
    @Config(sdk = [27], application = Application::class)
    fun `the first download starts before Android 12`() = assertDownloadRuns()

    @Test
    fun `the first download starts on a current Android`() = assertDownloadRuns()

    private fun assertDownloadRuns() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val workers = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker = object : CoroutineWorker(appContext, workerParameters) {
                override suspend fun doWork(): Result = Result.success()
            }
        }
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).setWorkerFactory(workers).build(),
        )
        AuraOriginalsDownloader.enqueue(context)
        WorkManagerTestInitHelper.getTestDriver(context)!!.setAllConstraintsMet(work(context).id)
        withTimeout(10_000) { while (!work(context).state.isFinished) delay(20) }

        assertEquals(WorkInfo.State.SUCCEEDED, work(context).state)
    }

    private fun work(context: Context): WorkInfo =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(AuraOriginalsDownloader.WORK_NAME).get().single()
}
