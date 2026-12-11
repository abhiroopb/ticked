import SwiftUI
import TickedKit
import UniformTypeIdentifiers

/// The home screen: the emergency button, every list with its progress, and the runs finished lately.
struct HomeView: View {
    @Environment(AppModel.self) private var model
    let open: (Route) -> Void
    /// The list showing on the right on iPad, highlighted here.
    let selectedListId: String?

    @State private var starting: Checklist?
    @State private var creating = false
    @State private var exporting = false
    @State private var importing = false
    @State private var showingDropbox = false
    @State private var backupDocument = BackupDocument(text: "")
    @State private var message: String?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                if let emergency = model.data.emergencyList() {
                    EmergencyButton(list: emergency, run: model.data.runFor(emergency.id)) {
                        model.apply { Ops.startRun($0, listId: emergency.id, name: "", date: nil, now: millis(), id: randomId()) }
                        open(.run(emergency.id))
                    }
                }
                if model.data.lists.isEmpty {
                    EmptyHome(onNew: { creating = true }, onRestore: { importing = true })
                } else {
                    Text("Your lists")
                        .font(.title3.weight(.bold))
                        .padding(.top, 6)
                    ForEach(model.data.lists) { list in
                        ListCard(
                            list: list,
                            run: model.data.runFor(list.id),
                            selected: list.id == selectedListId,
                            onOpen: {
                                if model.data.runFor(list.id) != nil { open(.run(list.id)) } else { starting = list }
                            },
                            onEdit: { open(.edit(list.id)) },
                            onMove: { delta in model.apply { Ops.moveList($0, listId: list.id, delta: delta) } }
                        )
                    }
                }
                if !model.data.history.isEmpty {
                    HStack {
                        Text("Done lately")
                            .font(.title3.weight(.bold))
                        Spacer()
                        if model.data.history.count > 4 {
                            Button("See all \(model.data.history.count)") { open(.history) }
                        }
                    }
                    .padding(.top, 10)
                    ForEach(model.data.history.prefix(4)) { entry in
                        HistoryRow(entry: entry)
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 32)
        }
        .background(Color(.systemGroupedBackground))
        .navigationTitle("Ticked")
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Menu {
                    Button("New list", systemImage: "plus") { creating = true }
                    Button("Back up to a file", systemImage: "square.and.arrow.up") {
                        backupDocument = BackupDocument(text: Codec.encode(model.data))
                        exporting = true
                    }
                    Button("Restore from a file", systemImage: "square.and.arrow.down") { importing = true }
                    if model.dropbox.available {
                        Button("Dropbox backup", systemImage: "externaldrive.badge.icloud") { showingDropbox = true }
                    }
                    if let emergency = model.data.emergencyList() {
                        Button("Edit the emergency list", systemImage: "flame") { open(.edit(emergency.id)) }
                    }
                    if !model.data.history.isEmpty {
                        Button("All past runs", systemImage: "clock") { open(.history) }
                    }
                } label: {
                    Image(systemName: "ellipsis.circle")
                        .accessibilityLabel("More")
                }
            }
            ToolbarItem(placement: .topBarTrailing) {
                Button { creating = true } label: { Image(systemName: "plus") }
                    .accessibilityLabel("New list")
            }
        }
        .sheet(item: $starting) { list in
            StartRunSheet(list: list) { name, date in
                model.apply { Ops.startRun($0, listId: list.id, name: name, date: date, now: millis(), id: randomId()) }
                starting = nil
                open(.run(list.id))
            }
        }
        .sheet(isPresented: $creating) {
            ListDetailsSheet(list: nil, hasEmergency: model.data.emergencyList() != nil) { name, icon, color, style in
                let list = Checklist(
                    id: randomId(), name: name, icon: icon, color: color, style: style,
                    sections: [ChecklistSection(id: randomId(), title: "", items: [])]
                )
                model.apply { Ops.addList($0, list) }
                creating = false
                open(.edit(list.id))
            } onDelete: {}
        }
        .sheet(isPresented: $showingDropbox) {
            DropboxSheet(backup: model.dropbox) { line in
                showingDropbox = false
                if let line { message = line }
            }
        }
        .fileExporter(
            isPresented: $exporting, document: backupDocument, contentType: .json,
            defaultFilename: "ticked-backup-\(Date().formatted(.iso8601.year().month().day()))"
        ) { result in
            if case .failure(let error) = result { message = "The backup was not saved: \(error.localizedDescription)" }
        }
        .fileImporter(isPresented: $importing, allowedContentTypes: [.json, .plainText, .data]) { result in
            switch result {
            case .success(let url):
                message = model.restore(from: url)
            case .failure(let error):
                message = "Nothing was restored: \(error.localizedDescription)"
            }
        }
        .alert(message ?? "", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) {
            Button("OK", role: .cancel) {}
        }
        .alert(model.setAsideNotice ?? "", isPresented: Binding(
            get: { model.setAsideNotice != nil }, set: { if !$0 { model.setAsideNotice = nil } }
        )) {
            Button("OK", role: .cancel) {}
        }
    }
}

private struct EmergencyButton: View {
    let list: Checklist
    let run: Run?
    let action: () -> Void

    var body: some View {
        let p = progressOf(list, run)
        Button(action: action) {
            HStack(spacing: 16) {
                Image(systemName: Theme.symbol(list.icon))
                    .font(.system(size: 30, weight: .bold))
                VStack(alignment: .leading, spacing: 2) {
                    Text("Evacuate")
                        .font(.system(size: 30, weight: .heavy))
                    Text(run != nil ? "In progress · \(p.done) of \(p.total) done" : "\(list.name) · \(p.total) steps")
                        .font(.subheadline.weight(.semibold))
                        .opacity(0.9)
                }
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.headline.weight(.bold))
            }
            .foregroundStyle(.white)
            .padding(22)
            .frame(maxWidth: .infinity)
            .background(Theme.alarm, in: RoundedRectangle(cornerRadius: 28, style: .continuous))
        }
        .buttonStyle(PressScale())
        .accessibilityLabel("Evacuate. Start \(list.name)")
        .padding(.top, 4)
    }
}

private struct ListCard: View {
    let list: Checklist
    let run: Run?
    let selected: Bool
    let onOpen: () -> Void
    let onEdit: () -> Void
    let onMove: (Int) -> Void

    var body: some View {
        let progress = progressOf(list, run)
        let color = Theme.listColor(list.color)
        HStack(spacing: 14) {
            Button(action: onOpen) {
                HStack(spacing: 14) {
                    Image(systemName: Theme.symbol(list.icon))
                        .font(.title2.weight(.semibold))
                        .foregroundStyle(Theme.onColor(list.color))
                        .frame(width: 52, height: 52)
                        .background(color, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                    VStack(alignment: .leading, spacing: 5) {
                        Text(list.name)
                            .font(.headline)
                            .foregroundStyle(.primary)
                        if let run {
                            Text(runLabel(run, progress))
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                            ProgressView(value: progress.fraction)
                                .tint(color)
                        } else {
                            Text(list.itemCount == 1 ? "1 item" : "\(list.itemCount) items")
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                        }
                    }
                    Spacer(minLength: 4)
                    Text(run == nil ? "Start" : "Resume")
                        .font(.subheadline.weight(.semibold))
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .foregroundStyle(run == nil ? color : Theme.onColor(list.color))
                        .background(run == nil ? color.opacity(0.14) : color, in: Capsule())
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(PressScale())
            Menu {
                Button("Edit list", systemImage: "pencil", action: onEdit)
                Button("Move up", systemImage: "arrow.up") { onMove(-1) }
                Button("Move down", systemImage: "arrow.down") { onMove(1) }
            } label: {
                Image(systemName: "ellipsis")
                    .font(.body.weight(.semibold))
                    .foregroundStyle(.secondary)
                    .frame(width: 32, height: 44)
                    .contentShape(Rectangle())
            }
            .accessibilityLabel("More for \(list.name)")
        }
        .padding(14)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
        .overlay {
            if selected {
                RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(color, lineWidth: 2)
            }
        }
    }

    private func runLabel(_ run: Run, _ p: RunProgress) -> String {
        var parts: [String] = []
        if !run.name.isEmpty { parts.append(run.name) }
        if let date = run.date { parts.append(Format.shortDate(date)) }
        parts.append("\(p.done) of \(p.total)")
        return parts.joined(separator: " · ")
    }
}

struct HistoryRow: View {
    let entry: HistoryEntry

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: Theme.symbol(entry.icon))
                .foregroundStyle(.secondary)
                .frame(width: 28)
            VStack(alignment: .leading, spacing: 2) {
                Text(entry.name.isEmpty ? entry.listName : "\(entry.listName) · \(entry.name)")
                    .font(.subheadline.weight(.semibold))
                Text(Format.finished(entry.finishedAt))
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
            Spacer()
            Text("\(entry.done) of \(entry.total)")
                .font(.footnote.monospacedDigit())
                .foregroundStyle(entry.done >= entry.total ? Color.green : Color.secondary)
        }
        .padding(.vertical, 4)
        .accessibilityElement(children: .combine)
    }
}

private struct EmptyHome: View {
    @Environment(AppModel.self) private var model
    let onNew: () -> Void
    let onRestore: () -> Void

    var body: some View {
        VStack(spacing: 16) {
            Image(systemName: "checklist")
                .font(.system(size: 52, weight: .semibold))
                .foregroundStyle(Theme.tangerine)
            Text("Lists you use again and again")
                .font(.title2.weight(.bold))
                .multilineTextAlignment(.center)
            Text("Start a list for a trip, tick things off, and it resets for next time. Restore a backup to bring your lists over.")
                .multilineTextAlignment(.center)
                .foregroundStyle(.secondary)
            HStack(spacing: 12) {
                Button("New list", action: onNew)
                    .buttonStyle(.borderedProminent)
                Button("Restore a backup", action: onRestore)
                    .buttonStyle(.bordered)
            }
            Button("Try the sample lists") {
                model.apply { Ops.addSamples($0, Samples.lists()) }
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 48)
    }
}

/// A small press-in for tappable cards.
struct PressScale: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(.spring(response: 0.25, dampingFraction: 0.6), value: configuration.isPressed)
    }
}

/// A backup file: the same JSON the app keeps, so export and import are a copy of the app's state.
struct BackupDocument: FileDocument {
    static let readableContentTypes: [UTType] = [.json]
    var text: String

    init(text: String) { self.text = text }

    init(configuration: ReadConfiguration) throws {
        text = String(decoding: configuration.file.regularFileContents ?? Data(), as: UTF8.self)
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: Data(text.utf8))
    }
}
