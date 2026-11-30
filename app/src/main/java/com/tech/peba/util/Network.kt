package com.tech.peba.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** O aparelho está conectado a uma rede com internet (Wi-Fi ou dados móveis)? */
fun Context.isOnline(): Boolean {
    val connectivity = getSystemService(ConnectivityManager::class.java) ?: return true
    val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
