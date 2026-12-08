package com.aibokey.keyboard.translation

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

interface NetworkStatus {
    fun isOnline(): Boolean
    fun isMetered(): Boolean
}

class AndroidNetworkStatus(context: Context) : NetworkStatus {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    private fun capabilities(): NetworkCapabilities? =
        connectivity?.activeNetwork?.let { connectivity.getNetworkCapabilities(it) }

    override fun isOnline(): Boolean =
        capabilities()?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

    override fun isMetered(): Boolean =
        capabilities()?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) != true
}
