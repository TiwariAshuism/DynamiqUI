package com.example.sdui.feature.home.mvi

sealed class HomeEffect {
    data class Navigate(val route: String, val transition: String = "none") : HomeEffect()
    data object NavigateBack : HomeEffect()
    data class OpenDeepLink(val uri: String, val fallbackUrl: String?) : HomeEffect()

    data class ShowSnackbar(val message: String, val action: SnackbarAction? = null) : HomeEffect()
    data class ShowToast(val message: String) : HomeEffect()

    data class TrackExperimentExposure(val name: String, val variant: String) : HomeEffect()
    data class TrackConversion(val experimentName: String, val eventName: String) : HomeEffect()

    data class ShareContent(val title: String, val url: String) : HomeEffect()
    data class RefreshAccessibilityFocus(val targetId: String) : HomeEffect()
}

data class SnackbarAction(val label: String, val intent: HomeIntent)
