package app.ticked.data

/**
 * Made-up starter lists for a fresh install, so there is something to try before you write your own. They are generic
 * on purpose: nobody's real plan. One of them is the emergency list, to show the big button and the evac screen.
 */
object Samples {

    fun lists(newId: () -> String = ::randomId): List<Checklist> {
        fun section(title: String, vararg items: String) =
            Section(newId(), title, items.map { Item(newId(), it) })

        val goBag = Checklist(
            newId(), "Go-bag", "fire", 6, ListStyle.EMERGENCY,
            listOf(
                section(
                    "",
                    "Grab the go-bag by the door",
                    "Phone, charger and wallet",
                    "Medicine for three days",
                    "Water for everyone",
                    "Pets in their carriers",
                    "Close the windows and doors",
                    "Leave a note saying where you went",
                    "Text everyone that you're out",
                ),
            ),
        )
        val weekend = Checklist(
            newId(), "Weekend away", "luggage", 0, ListStyle.NORMAL,
            listOf(
                section("Clothes", "T-shirts", "A warm layer", "Comfy shoes", "Pyjamas", "Swimsuit"),
                section("Wash bag", "Toothbrush and toothpaste", "Sunscreen", "Any medicine"),
                section("Tech", "Phone charger", "Headphones", "Book or e-reader"),
                section("Before you leave", "Water the plants", "Take out the bins", "Lock the back door"),
            ),
        )
        val beach = Checklist(
            newId(), "Beach day", "beach", 3, ListStyle.NORMAL,
            listOf(
                section(
                    "",
                    "Towels",
                    "Sunscreen",
                    "Hats and sunglasses",
                    "Snacks and cold drinks",
                    "Umbrella",
                    "Bucket and spade",
                    "Bag for wet things",
                ),
            ),
        )
        return listOf(goBag, weekend, beach)
    }
}
