import SwiftUI
import TickedKit

/// Starting a run: an optional trip name and date.
struct StartRunSheet: View {
    let list: Checklist
    let onStart: (String, String?) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var hasDate = false
    @State private var date = Date()

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("Trip name, if you like", text: $name)
                        .textInputAutocapitalization(.words)
                        .submitLabel(.go)
                        .onSubmit(start)
                    Toggle("Add a date", isOn: $hasDate.animation())
                    if hasDate {
                        DatePicker("Date", selection: $date, displayedComponents: .date)
                    }
                } footer: {
                    Text("\(list.itemCount) items. Ticks are kept until you finish.")
                }
            }
            .navigationTitle("Start \(list.name)")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("Start ticking", action: start).bold() }
            }
        }
        .presentationDetents([.medium, .large])
    }

    private func start() {
        onStart(name, hasDate ? Format.iso(date) : nil)
    }
}

/// A new list, or a list's name, icon, colour and emergency setting.
struct ListDetailsSheet: View {
    let list: Checklist?
    let hasEmergency: Bool
    let onSave: (String, String, Int, TickedKit.ListStyle) -> Void
    let onDelete: () -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var name: String
    @State private var icon: String
    @State private var color: Int
    @State private var emergency: Bool
    @State private var confirmDelete = false

    init(list: Checklist?, hasEmergency: Bool, onSave: @escaping (String, String, Int, TickedKit.ListStyle) -> Void,
         onDelete: @escaping () -> Void) {
        self.list = list
        self.hasEmergency = hasEmergency
        self.onSave = onSave
        self.onDelete = onDelete
        _name = State(initialValue: list?.name ?? "")
        _icon = State(initialValue: list?.icon ?? "luggage")
        _color = State(initialValue: list?.color ?? 0)
        _emergency = State(initialValue: list?.style == .emergency)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Name") {
                    TextField("Name", text: $name)
                        .textInputAutocapitalization(.sentences)
                }
                Section("Icon") {
                    LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 6), spacing: 8) {
                        ForEach(Theme.listIcons, id: \.key) { option in
                            Button {
                                icon = option.key
                            } label: {
                                Image(systemName: option.symbol)
                                    .font(.title3)
                                    .frame(width: 44, height: 44)
                                    .foregroundStyle(icon == option.key ? Theme.onColor(color) : .primary)
                                    .background(icon == option.key ? Theme.listColor(color) : Color(.tertiarySystemFill),
                                                in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel(option.key)
                            .accessibilityAddTraits(icon == option.key ? .isSelected : [])
                        }
                    }
                    .padding(.vertical, 4)
                }
                Section("Colour") {
                    HStack(spacing: 10) {
                        ForEach(0..<listColorCount, id: \.self) { i in
                            Button {
                                color = i
                            } label: {
                                Circle()
                                    .fill(Theme.listColor(i))
                                    .frame(width: 36, height: 36)
                                    .overlay {
                                        if color == i {
                                            Image(systemName: "checkmark")
                                                .font(.caption.weight(.heavy))
                                                .foregroundStyle(Theme.onColor(i))
                                        }
                                    }
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel("Colour \(i + 1)")
                            .accessibilityAddTraits(color == i ? .isSelected : [])
                        }
                    }
                    .padding(.vertical, 4)
                }
                Section {
                    Toggle("Emergency list", isOn: $emergency)
                } footer: {
                    Text(hasEmergency && list?.style != .emergency
                         ? "Gets the big red button on the home screen, in place of the current one."
                         : "Gets the big red button on the home screen and a black, large-type screen.")
                }
                if list != nil {
                    Section {
                        Button("Delete this list", role: .destructive) { confirmDelete = true }
                    }
                }
            }
            .navigationTitle(list == nil ? "New list" : "List details")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button(list == nil ? "Create" : "Save") {
                        onSave(name.trimmingCharacters(in: .whitespacesAndNewlines), icon, color, emergency ? .emergency : .normal)
                    }
                    .bold()
                    .disabled(name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
            }
            .alert("Delete \(list?.name ?? "this list")?", isPresented: $confirmDelete) {
                Button("Delete", role: .destructive, action: onDelete)
                Button("Cancel", role: .cancel) {}
            } message: {
                Text("Its \(list?.itemCount ?? 0) items go with it. Past runs stay in history.")
            }
        }
    }
}

/// Changing an item's text and note, or a group's name.
struct TextSheet: View {
    let title: String
    let label: String
    let showNote: Bool
    let onSave: (String, String) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var text: String
    @State private var note: String

    init(title: String, label: String, text: String, note: String = "", showNote: Bool,
         onSave: @escaping (String, String) -> Void) {
        self.title = title
        self.label = label
        self.showNote = showNote
        self.onSave = onSave
        _text = State(initialValue: text)
        _note = State(initialValue: note)
    }

    var body: some View {
        NavigationStack {
            Form {
                TextField(label, text: $text, axis: .vertical)
                if showNote {
                    TextField("Note or link", text: $note, axis: .vertical)
                        .textInputAutocapitalization(.never)
                        .keyboardType(.default)
                }
            }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") { onSave(text, note) }
                        .bold()
                        .disabled(showNote && text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
            }
        }
        .presentationDetents([.medium])
    }
}
