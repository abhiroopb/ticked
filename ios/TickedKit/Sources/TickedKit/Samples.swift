import Foundation

/// Made-up starter lists for a fresh install, so there is something to try before you write your own. They are
/// generic on purpose and match the Android app's samples. One of them is the emergency list.
public enum Samples {

    public static func lists(newId: () -> String = randomId) -> [Checklist] {
        func section(_ title: String, _ items: String...) -> ChecklistSection {
            let sid = newId()
            return ChecklistSection(id: sid, title: title, items: items.map { Item(id: newId(), text: $0) })
        }

        let goBag = Checklist(
            id: newId(), name: "Go-bag", icon: "fire", color: 6, style: .emergency,
            sections: [
                section(
                    "",
                    "Grab the go-bag by the door",
                    "Phone, charger and wallet",
                    "Medicine for three days",
                    "Water for everyone",
                    "Pets in their carriers",
                    "Close the windows and doors",
                    "Leave a note saying where you went",
                    "Text everyone that you're out"
                ),
            ]
        )
        let weekend = Checklist(
            id: newId(), name: "Weekend away", icon: "luggage", color: 0, style: .normal,
            sections: [
                section("Clothes", "T-shirts", "A warm layer", "Comfy shoes", "Pyjamas", "Swimsuit"),
                section("Wash bag", "Toothbrush and toothpaste", "Sunscreen", "Any medicine"),
                section("Tech", "Phone charger", "Headphones", "Book or e-reader"),
                section("Before you leave", "Water the plants", "Take out the bins", "Lock the back door"),
            ]
        )
        let beach = Checklist(
            id: newId(), name: "Beach day", icon: "beach", color: 3, style: .normal,
            sections: [
                section(
                    "",
                    "Towels",
                    "Sunscreen",
                    "Hats and sunglasses",
                    "Snacks and cold drinks",
                    "Umbrella",
                    "Bucket and spade",
                    "Bag for wet things"
                ),
            ]
        )
        return [goBag, weekend, beach]
    }

    /// A screenshot state: the samples with one weekend run part way through and two finished runs in history. Used by
    /// the `-sampleData` launch argument, so README screenshots never show anyone's real lists.
    public static func screenshotData(now: Int64) -> AppData {
        var n = 0
        let lists = Samples.lists { n += 1; return "s\(n)" }
        var d = AppData(lists: lists)
        let weekend = lists[1]
        d = Ops.startRun(d, listId: weekend.id, name: "Lake cabin", date: nil, now: now - 3_600_000, id: "run1")
        for item in weekend.sections[0].items.prefix(3) + weekend.sections[1].items.prefix(2) {
            d = Ops.toggle(d, listId: weekend.id, itemId: item.id)
        }
        let beach = lists[2]
        d = Ops.startRun(d, listId: beach.id, name: "", date: nil, now: now - 9 * 86_400_000, id: "run2")
        for item in beach.sections[0].items { d = Ops.toggle(d, listId: beach.id, itemId: item.id) }
        d = Ops.finishRun(d, listId: beach.id, now: now - 9 * 86_400_000 + 7_200_000, id: "h1")
        d = Ops.startRun(d, listId: lists[0].id, name: "Drill", date: nil, now: now - 20 * 86_400_000, id: "run3")
        for item in lists[0].sections[0].items { d = Ops.toggle(d, listId: lists[0].id, itemId: item.id) }
        d = Ops.finishRun(d, listId: lists[0].id, now: now - 20 * 86_400_000 + 600_000, id: "h2")
        return d
    }
}
