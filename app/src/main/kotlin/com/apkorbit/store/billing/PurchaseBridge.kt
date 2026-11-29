package com.apkorbit.store.billing

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Buying a paid app.
 *
 * Preferred path: APKOrbit's microG build (see gms/README.md) exposes [ACTION_PURCHASE_APP], which
 * opens Google's own payment sheet (card or Play balance) for the signed-in account. APKOrbit only
 * hands over the package and account; it never sees payment details.
 *
 * Fallback, until that exists or when Google refuses the device: open the app's page on the
 * Play website, buy there with the same account, then come back and install from APKOrbit.
 */
class PurchaseBridge(private val context: Context) {

    enum class Route { MICROG, WEB }

    fun availableRoute(): Route =
        if (purchaseIntent("", null).resolveActivity(context.packageManager) != null) Route.MICROG else Route.WEB

    fun purchase(packageName: String, accountEmail: String?): Route {
        if (availableRoute() == Route.MICROG) {
            try {
                context.startActivity(purchaseIntent(packageName, accountEmail).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return Route.MICROG
            } catch (_: ActivityNotFoundException) {
                // Fall through to the web.
            }
        }
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(web)
        return Route.WEB
    }

    private fun purchaseIntent(packageName: String, accountEmail: String?) = Intent(ACTION_PURCHASE_APP)
        .setPackage(MICROG_PACKAGE)
        .putExtra(EXTRA_PACKAGE, packageName)
        .apply { if (accountEmail != null) putExtra(EXTRA_ACCOUNT, accountEmail) }

    companion object {
        /** Implemented by APKOrbit's microG fork; see gms/README.md, step 3. */
        const val ACTION_PURCHASE_APP = "com.apkorbit.gms.action.PURCHASE_APP"
        const val EXTRA_PACKAGE = "package_name"
        const val EXTRA_ACCOUNT = "account_name"
        const val MICROG_PACKAGE = "com.google.android.gms"
    }
}
