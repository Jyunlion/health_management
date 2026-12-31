package io.github.jyunlion.healthhub.product

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.jyunlion.healthhub.journal.FakeJournalRepository
import io.github.jyunlion.healthhub.journal.JournalRepository

class FakeLookup : ProductLookup {
    val asked = mutableListOf<String>()
    val results = ArrayDeque<LookupResult>()

    override suspend fun find(barcode: String): LookupResult {
        asked += barcode
        return results.removeFirst()
    }
}

fun productSettings() = ProductSettings(ApplicationProvider.getApplicationContext<Context>())

fun scansWith(
    repository: JournalRepository = FakeJournalRepository(),
    lookup: ProductLookup = FakeLookup(),
    settings: ProductSettings = productSettings(),
) = ScanViewModel(repository, lookup, settings)
