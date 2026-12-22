package com.standby.amoled

import com.standby.amoled.data.PhotoThemeStore
import com.standby.amoled.i18n.AppLanguage
import com.standby.amoled.i18n.AppStringsProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoThemeStoreTest {

    @Test
    fun planPhotoImportComputesAllowedAndSkippedCountsAccurately() {
        val plenty = PhotoThemeStore.planPhotoImport(existingCount = 10, requestedCount = 5, maxPhotos = 50)
        assertEquals(5, plenty.allowedCount)
        assertEquals(0, plenty.skippedForLimitCount)
        assertEquals(40, plenty.remainingSlots)

        val partial = PhotoThemeStore.planPhotoImport(existingCount = 45, requestedCount = 10, maxPhotos = 50)
        assertEquals(5, partial.allowedCount)
        assertEquals(5, partial.skippedForLimitCount)
        assertEquals(5, partial.remainingSlots)

        val full = PhotoThemeStore.planPhotoImport(existingCount = 50, requestedCount = 5, maxPhotos = 50)
        assertEquals(0, full.allowedCount)
        assertEquals(5, full.skippedForLimitCount)
        assertEquals(0, full.remainingSlots)

        val overMax = PhotoThemeStore.planPhotoImport(existingCount = 55, requestedCount = 3, maxPhotos = 50)
        assertEquals(0, overMax.allowedCount)
        assertEquals(3, overMax.skippedForLimitCount)
        assertEquals(0, overMax.remainingSlots)
    }

    @Test
    fun photoImportFeedbackStringsExistInAllLanguages() {
        for (lang in AppLanguage.entries) {
            val s = AppStringsProvider.forLanguage(lang).photoImport
            assertTrue(s.limitReachedFormat.contains("%d"))
            assertTrue(s.partialImportFormat.contains("%d"))
            assertTrue(s.importFailedMsg.isNotBlank())
        }
    }
}
