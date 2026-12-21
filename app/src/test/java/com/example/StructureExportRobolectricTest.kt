package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.export.StructureDownloadManager
import com.example.parser.McWorldParser
import com.example.parser.SampleWorldGenerator
import com.example.viewmodel.MainViewModel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StructureExportRobolectricTest {

    @Test
    fun `prepareShareUri writes valid mcstructure file with FileProvider uri`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val worldBytes = SampleWorldGenerator.createSampleMcWorldBytes()
        val report = McWorldParser.parseFromStream(
            inputStream = ByteArrayInputStream(worldBytes),
            fileName = "test.mcworld",
            fileSizeBytes = worldBytes.size.toLong(),
        )
        val first = report.structures.first()
        val shareUri = StructureDownloadManager.prepareShareUri(context, first)

        assertTrue(shareUri.toString().endsWith(".mcstructure"))
        val readBack = context.contentResolver.openInputStream(shareUri)?.use { it.readBytes() }
        assertArrayEquals(first.rawBytes, readBack)
        assertEquals("StructCraft", context.getString(R.string.app_name))
    }

    @Test
    fun `viewModel closeWorld clears worldReport and selectedStructureId`() {
        val vm = MainViewModel()
        vm.selectStructure("test-id")
        assertEquals("test-id", vm.uiState.value.selectedStructureId)

        vm.closeWorld()
        assertNull(vm.uiState.value.worldReport)
        assertNull(vm.uiState.value.selectedStructureId)
    }
}
