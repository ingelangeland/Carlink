plugins {
    id("com.android.application") version "8.7.3" apply false
    id("com.android.library") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
}

// Signeringsnøkkelen er hemmelig og ligger IKKE i repoet (repoet er offentlig):
//  - GitHub: hemmelighetene CARLINK_KEYSTORE_B64 og CARLINK_KEYSTORE_PASSWORD (se .github/workflows)
//    → miljøvariablene CARLINK_KEYSTORE (sti til fila) og CARLINK_KEYSTORE_PASSWORD
//  - Eierens PC: Dokumenter/CarLink-nokkel/carlink-ny.p12 og passord.txt
// Finnes den ikke, blir release-bygget usignert og debug-bygget får Androids testnøkkel:
// da kan ingen av dem installeres oppå CarLink, så ingenting feil slipper ut.
// GitHub signerer i tillegg med nøkkelbytte (gammel → ny nøkkel), se signing/README.md.
val carlinkKey: Map<String, String>? = run {
    val env = System.getenv("CARLINK_KEYSTORE")
    if (!env.isNullOrBlank()) return@run mapOf("file" to env, "password" to System.getenv("CARLINK_KEYSTORE_PASSWORD").orEmpty())
    val dir = File(System.getProperty("user.home"), "Documents/CarLink-nokkel")
    val ks = File(dir, "carlink-ny.p12")
    val pw = File(dir, "passord.txt")
    if (ks.isFile && pw.isFile) mapOf("file" to ks.path, "password" to pw.readText().trim()) else null
}
if (carlinkKey == null) logger.warn("CarLink: signing key not found – release APKs will be unsigned")
extra["carlinkKey"] = carlinkKey
