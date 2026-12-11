import SwiftUI
import TickedKit

/// Editing a list: groups and items in one reorderable list. Drag the handles to move things, tap an item to change it,
/// and add items at the end of each group.
struct EditView: View {
    @Environment(AppModel.self) private var model
    let list: Checklist
    let onDeleted: () -> Void

    @State private var editingItem: Item?
    @State private var renaming: ChecklistSection?
    @State private var addingGroup = false
    @State private var details = false
    @State private var deletingSection: ChecklistSection?
    @State private var drafts: [String: String] = [:]
    @State private var lastDeleted: (item: Item, sectionId: String, index: Int)?
    @FocusState private var focusedSection: String?

    private enum Row: Identifiable {
        case header(ChecklistSection)
        case item(Item, sectionId: String)
        case add(ChecklistSection)

        var id: String {
            switch self {
            case .header(let s): return "s:\(s.id)"
            case .item(let i, _): return "i:\(i.id)"
            case .add(let s): return "a:\(s.id)"
            }
        }
    }

    private var rows: [Row] {
        list.sections.flatMap { s in [Row.header(s)] + s.items.map { Row.item($0, sectionId: s.id) } + [Row.add(s)] }
    }

    var body: some View {
        List {
            Section {
                Text("Hold a handle to drag. Tap an item to change it.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .listRowBackground(Color.clear)
            }
            Section {
                ForEach(rows) { row in
                    switch row {
                    case .header(let s):
                        header(s)
                            .moveDisabled(list.sections.count < 2)
                    case .item(let item, let sectionId):
                        itemRow(item, sectionId: sectionId)
                    case .add(let s):
                        addRow(s)
                            .moveDisabled(true)
                            .deleteDisabled(true)
                    }
                }
                .onMove(perform: move)
                .onDelete { offsets in
                    for i in offsets {
                        if case .item(let item, let sectionId) = rows[i] { delete(item, sectionId: sectionId) }
                    }
                }
            }
            Section {
                Button("Add a group", systemImage: "plus") { addingGroup = true }
            }
        }
        .environment(\.editMode, .constant(.active))
        .navigationTitle(list.name)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button("Details") { details = true }
            }
        }
        .safeAreaInset(edge: .bottom) {
            if let deleted = lastDeleted {
                HStack {
                    Text("Deleted \(deleted.item.text)")
                        .lineLimit(1)
                    Spacer()
                    Button("Undo") { undoDelete() }
                        .bold()
                }
                .padding()
                .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                .padding()
                .transition(.move(edge: .bottom).combined(with: .opacity))
                .task(id: deleted.item.id) {
                    try? await Task.sleep(for: .seconds(5))
                    withAnimation { lastDeleted = nil }
                }
            }
        }
        .sheet(item: $editingItem) { item in
            TextSheet(title: "Change item", label: "Item", text: item.text, note: item.note, showNote: true) { text, note in
                model.apply { Ops.editItem($0, listId: list.id, itemId: item.id, text: text, note: note) }
                editingItem = nil
            }
        }
        .sheet(item: $renaming) { section in
            TextSheet(title: "Group name", label: "Name", text: section.title, showNote: false) { text, _ in
                model.apply { Ops.renameSection($0, listId: list.id, sectionId: section.id, title: text) }
                renaming = nil
            }
        }
        .sheet(isPresented: $addingGroup) {
            TextSheet(title: "New group", label: "Name, such as Clothes", text: "", showNote: false) { text, _ in
                let id = randomId()
                model.apply { Ops.addSection($0, listId: list.id, title: text, id: id) }
                addingGroup = false
                focusedSection = id
            }
        }
        .sheet(isPresented: $details) {
            ListDetailsSheet(list: list, hasEmergency: model.data.emergencyList() != nil) { name, icon, color, style in
                model.apply { Ops.updateListMeta($0, listId: list.id, name: name, icon: icon, color: color, style: style) }
                details = false
            } onDelete: {
                details = false
                model.apply { Ops.deleteList($0, listId: list.id) }
                onDeleted()
            }
        }
        .alert(deleteTitle,
               isPresented: Binding(get: { deletingSection != nil }, set: { if !$0 { deletingSection = nil } })) {
            Button("Delete", role: .destructive) {
                if let s = deletingSection { model.apply { Ops.deleteSection($0, listId: list.id, sectionId: s.id) } }
                deletingSection = nil
            }
            Button("Cancel", role: .cancel) { deletingSection = nil }
        } message: {
            Text("Its \(deletingSection?.items.count ?? 0) items go with it.")
        }
    }

    private var deleteTitle: String {
        guard let s = deletingSection else { return "" }
        return "Delete \(s.title.isEmpty ? "this group" : s.title)?"
    }

    private func header(_ s: ChecklistSection) -> some View {
        HStack {
            Text(s.title.isEmpty ? "Untitled group" : s.title)
                .font(.headline)
                .foregroundStyle(s.title.isEmpty ? Color.secondary : Color.primary)
            Spacer()
            Menu {
                Button("Rename", systemImage: "pencil") { renaming = s }
                Button("Move up", systemImage: "arrow.up") {
                    model.apply { Ops.moveSection($0, listId: list.id, sectionId: s.id, delta: -1) }
                }
                Button("Move down", systemImage: "arrow.down") {
                    model.apply { Ops.moveSection($0, listId: list.id, sectionId: s.id, delta: 1) }
                }
                Button("Delete group", systemImage: "trash", role: .destructive) { deletingSection = s }
            } label: {
                Image(systemName: "ellipsis.circle")
                    .accessibilityLabel("Group options")
            }
        }
        .padding(.top, 6)
        .deleteDisabled(true)
    }

    private func itemRow(_ item: Item, sectionId: String) -> some View {
        Button {
            editingItem = item
        } label: {
            VStack(alignment: .leading, spacing: 2) {
                Text(item.text)
                    .foregroundStyle(.primary)
                if !item.note.isEmpty {
                    Text(item.note)
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
            }
            .padding(.leading, 12)
        }
        .accessibilityAction(named: "Delete") { delete(item, sectionId: sectionId) }
    }

    private func addRow(_ s: ChecklistSection) -> some View {
        let binding = Binding(get: { drafts[s.id, default: ""] }, set: { drafts[s.id] = $0 })
        return HStack {
            Image(systemName: "plus")
                .foregroundStyle(.secondary)
            TextField("Add an item", text: binding)
                .focused($focusedSection, equals: s.id)
                .submitLabel(.next)
                .onSubmit {
                    let text = drafts[s.id, default: ""]
                    model.apply { Ops.addItem($0, listId: list.id, sectionId: s.id, text: text, id: randomId()) }
                    drafts[s.id] = ""
                    // Keep the keyboard up for the next item.
                    focusedSection = s.id
                }
        }
        .padding(.leading, 12)
    }

    private func delete(_ item: Item, sectionId: String) {
        let index = list.sections.first { $0.id == sectionId }?.items.firstIndex { $0.id == item.id } ?? 0
        model.apply { Ops.deleteItem($0, listId: list.id, itemId: item.id) }
        withAnimation { lastDeleted = (item, sectionId, index) }
    }

    private func undoDelete() {
        guard let deleted = lastDeleted else { return }
        model.apply { d in
            let added = Ops.addItem(d, listId: list.id, sectionId: deleted.sectionId, text: deleted.item.text, id: deleted.item.id)
            let edited = Ops.editItem(added, listId: list.id, itemId: deleted.item.id, text: deleted.item.text, note: deleted.item.note)
            guard let l = edited.list(list.id) else { return edited }
            var order = Ops.flatOrder(l)
            let key = "i:\(deleted.item.id)"
            order.removeAll { $0 == key }
            // Put it back where it was in its group.
            guard let head = order.firstIndex(of: "s:\(deleted.sectionId)") else { return edited }
            order.insert(key, at: min(head + 1 + deleted.index, nextHeader(after: head, in: order)))
            return Ops.applyOrder(edited, listId: list.id, order: order)
        }
        withAnimation { lastDeleted = nil }
    }

    private func nextHeader(after head: Int, in order: [String]) -> Int {
        order[(head + 1)...].firstIndex { $0.hasPrefix("s:") } ?? order.count
    }

    /// Turns a drag in the visible rows into the flat order `Ops.applyOrder` expects. The add rows are not part of it.
    private func move(from source: IndexSet, to destination: Int) {
        var visible = rows.map(\.id)
        visible.move(fromOffsets: source, toOffset: destination)
        let moved = source.map { rows[$0] }
        var order = visible.filter { !$0.hasPrefix("a:") }
        // A header moves with its items.
        if moved.count == 1, case .header(let s) = moved[0] {
            let itemKeys = s.items.map { "i:\($0.id)" }
            order.removeAll { itemKeys.contains($0) }
            if let at = order.firstIndex(of: "s:\(s.id)") { order.insert(contentsOf: itemKeys, at: at + 1) }
        }
        model.apply { Ops.applyOrder($0, listId: list.id, order: order) }
    }
}
