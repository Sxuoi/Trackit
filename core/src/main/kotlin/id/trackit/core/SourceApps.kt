package id.trackit.core

/** [family] groups apps that can both announce the same payment, e.g. BCA mobile and myBCA. */
data class SourceApp(val packageName: String, val displayName: String, val family: String)

/** Package names checked against Google Play on 2026-12-19. */
object SourceApps {
    val all: List<SourceApp> = listOf(
        // Settings shows this order. The first app of a family gives it its name.
        SourceApp("com.shopeepay.id", "ShopeePay", "shopeepay"),
        SourceApp("com.shopee.id", "Shopee", "shopeepay"),
        SourceApp("com.gojek.gopay", "GoPay", "gopay"),
        SourceApp("com.gojek.app", "Gojek", "gopay"),
        SourceApp("id.dana", "DANA", "dana"),
        SourceApp("com.jago.digitalBanking", "Bank Jago", "jago"),
        SourceApp("id.co.bri.brimo", "BRImo", "bri"),
        SourceApp("com.krom.android", "Krom Bank", "krom"),
        SourceApp("ovo.id", "OVO", "ovo"),
        SourceApp("com.telkom.mwallet", "LinkAja", "linkaja"),
        SourceApp("com.bca", "BCA mobile", "bca"),
        SourceApp("com.bca.mybca.omni.android", "myBCA", "bca"),
        SourceApp("com.bcadigital.blu", "blu", "blu"),
        SourceApp("id.bmri.livin", "Livin' by Mandiri", "mandiri"),
        SourceApp("src.com.bni", "BNI Mobile Banking", "bni"),
        SourceApp("id.bni.wondr", "wondr by BNI", "bni"),
        SourceApp("com.bsm.activity2", "BSI Mobile", "bsi"),
        SourceApp("co.id.bankbsi.superapp", "BYOND by BSI", "bsi"),
        SourceApp("id.co.bankbkemobile.digitalbank", "SeaBank", "seabank"),
        SourceApp("com.btpn.dc", "Jenius", "jenius"),
        SourceApp("com.alloapp.yump", "Allo Bank", "allo"),
    )

    private val byPackage = all.associateBy { it.packageName }

    fun find(packageName: String): SourceApp? = byPackage[packageName]
}
