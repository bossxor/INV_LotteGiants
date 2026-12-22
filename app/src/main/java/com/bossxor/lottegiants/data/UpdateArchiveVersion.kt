package com.bossxor.lottegiants.data

internal enum class UpdateArchiveProblem {
    DifferentPackage,
    NotANewerVersion,
    VersionMismatch,
}

/** Match the advertised release before asking Android to install a downloaded file. */
internal fun updateArchiveProblem(
    installedPackage: String,
    installedVersionCode: Long,
    archivePackage: String,
    archiveVersionCode: Long,
    expectedVersionCode: Long,
): UpdateArchiveProblem? {
    if (archivePackage != installedPackage) return UpdateArchiveProblem.DifferentPackage
    if (archiveVersionCode <= installedVersionCode) return UpdateArchiveProblem.NotANewerVersion
    if (expectedVersionCode > 0 && archiveVersionCode != expectedVersionCode) {
        return UpdateArchiveProblem.VersionMismatch
    }
    return null
}
