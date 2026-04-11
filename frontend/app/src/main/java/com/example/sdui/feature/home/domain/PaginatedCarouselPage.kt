package com.example.sdui.feature.home.domain

import com.example.sdui.models.ScreenResponse
import com.example.sdui.models.UIComponent
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PaginatedCarouselPage(
    val items: List<UIComponent>,
    @SerialName("next_page_url") val nextPageUrl: String?,
)

object SduiCarouselPageMerger {
    fun appendItems(
        screen: ScreenResponse,
        listId: String,
        page: PaginatedCarouselPage,
    ): ScreenResponse {
        val updatedRoot = appendToList(screen.screen, listId, page.items)
        return screen.copy(screen = updatedRoot)
    }

    private fun appendToList(
        root: UIComponent,
        targetId: String,
        items: List<UIComponent>,
    ): UIComponent {
        if (root.id == targetId) return root.copy(children = root.children + items)
        return root.copy(children = root.children.map { appendToList(it, targetId, items) })
    }
}
