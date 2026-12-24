package eu.toldi.infinityforlemmy.inbox

import eu.toldi.infinityforlemmy.apis.ApiCall
import eu.toldi.infinityforlemmy.apis.LemmyAPI
import eu.toldi.infinityforlemmy.apis.ListingViewModel
import eu.toldi.infinityforlemmy.apis.LoadFailure

/** Loads the inbox: one of the lists that the instance has for it, or several as one. */
class InboxLoader(
    private val api: LemmyAPI,
    private val account: String?,
    private val token: String?,
    kinds: List<InboxKind>,
    private val isUnreadOnly: Boolean,
) : ListingViewModel.Pages<InboxItem> {
    /** One of the instance's lists, as far as it is here. */
    class Box(val kind: InboxKind, private val isUnreadOnly: Boolean) {
        private val items = HashMap<Int, InboxItem>()
        private var pages = 0
        /** How many pages brought nothing new. */
        private var skipped = 0

        /** The number of the next page. A list of unread things does not have those any more that were read meanwhile. */
        val nextPage: Int
            get() = 1 + if (isUnreadOnly) items.values.count { !it.isRead } / InboxKind.PAGE_SIZE + skipped else pages

        /** @return those that were not here before: when something comes, everything else in the list moves on */
        fun add(page: List<InboxItem>): List<InboxItem> {
            val new = page.filter { it.id !in items }
            new.associateByTo(items) { it.id }
            pages++
            if (new.isEmpty()) {
                skipped++
            }
            return new
        }
    }

    private val boxes = kinds.map { Box(it, isUnreadOnly) }
    private val merged = NewestFirst(boxes.size, InboxItem::time)

    override fun loadNext(listener: ApiCall.Listener<ListingViewModel.Page<InboxItem>>) {
        val unclear = merged.unclear
        var open = unclear.size
        var failure: LoadFailure? = null
        if (open == 0) {
            handOut(listener)
        }
        for (number in unclear) {
            val box = boxes[number]
            val call = box.kind.request(api, box.nextPage, isUnreadOnly, token)
            ApiCall.start(call, { body -> box.kind.read(body, account) }, object : ApiCall.Listener<InboxKind.Page> {
                override fun onSuccess(result: InboxKind.Page) {
                    merged.add(number, box.add(result.items), result.hasMore)
                    goOn()
                }

                override fun onFailure(reason: LoadFailure) {
                    failure = reason
                    goOn()
                }

                private fun goOn() {
                    open--
                    if (open == 0) {
                        // Another try only asks for what is still missing.
                        failure?.let(listener::onFailure) ?: handOut(listener)
                    }
                }
            })
        }
    }

    private fun handOut(listener: ApiCall.Listener<ListingViewModel.Page<InboxItem>>) {
        val items = merged.take()
        if (items.isEmpty() && !merged.isAtEnd) {
            // The pages had nothing new, or only messages that the user has sent.
            loadNext(listener)
        } else {
            listener.onSuccess(ListingViewModel.Page(items, merged.isAtEnd))
        }
    }
}
