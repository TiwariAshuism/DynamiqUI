package com.example.sdui.feature.home.domain

import com.example.sdui.navigation.Screen

/**
 * BFF / NavController route the shell is loading. Mirrors back-stack destination +
 * optional detail argument.
 */
data class NavLoadTarget(
    val routePattern: String,
    val detailContentId: String?,
) {
    fun isHomeTab(): Boolean =
        detailContentId == null && routePattern == Screen.Home.route
}
