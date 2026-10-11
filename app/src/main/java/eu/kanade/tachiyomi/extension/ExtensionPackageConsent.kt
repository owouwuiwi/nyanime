package eu.kanade.tachiyomi.extension

import eu.kanade.domain.extension.ExtensionCatalogueTrust
import eu.kanade.tachiyomi.data.imported.ImportedApkRecord
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object ExtensionPackageConsent {
    fun trusted(record: ImportedApkRecord): Boolean = record.trusted &&
        (
            record.catalogueConsent == null ||
                ExtensionCatalogueTrust(Injekt.get()).permits(record.repository, record.catalogueConsent)
            )
}
