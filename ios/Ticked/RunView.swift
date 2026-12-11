import SwiftUI
import TickedKit
import UIKit

/// One run of a list: tick things off, then finish. Emergency lists get big numbered steps on black that never move.
struct RunView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.accessibilityVoiceOverEnabled) private var voiceOver
    let list: Checklist
    let run: Run?
    let onEdit: () -> Void
    let onClose: () -> Void

    @State private var settled: Set<String> = []
    @State private var confirmFinish = false
    @State private var confirmDiscard = false
    @State private var dismissed = false
    @State private var tickCount = 0
    @State private var untickCount = 0

    private var emergency: Bool { list.style == .emergency }

    var body: some View {
        if let run {
            content(run)
        } else {
            NotRunning(list: list) {
                model.apply { Ops.startRun($0, listId: list.id, name: "", date: nil, now: millis(), id: randomId()) }
            }
        }
    }

    @ViewBuilder
    private func content(_ run: Run) -> some View {
        let p = progressOf(list, run)
        let look = RunLook(emergency: emergency, hue: Theme.listColor(list.color))
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0, pinnedViews: [.sectionHeaders]) {
                header(run, p, look)
                rows(run, look)
                if p.total == 0 {
                    Text("This list has nothing on it yet. Add items from the menu: Edit this list.")
                        .foregroundStyle(look.dim)
                        .padding(20)
                }
            }
            .padding(.bottom, 120)
        }
        .background(look.bg.ignoresSafeArea())
        .safeAreaInset(edge: .bottom) {
            finishBar(p, look)
        }
        .overlay(alignment: .bottom) {
            if p.complete && !dismissed {
                Celebration(
                    emergency: emergency,
                    title: run.name.isEmpty ? list.name : run.name,
                    detail: (["\(p.done) of \(p.total)"] + [Format.duration(ms: millis() - run.startedAt)].compactMap { $0 })
                        .joined(separator: " · "),
                    onFinish: finish,
                    onKeep: { withAnimation { dismissed = true } }
                )
                .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .animation(.spring(response: 0.45, dampingFraction: 0.78), value: p.complete)
        .onChange(of: p.complete) { _, complete in if !complete { dismissed = false } }
        .sensoryFeedback(.impact(weight: emergency ? .heavy : .light), trigger: tickCount)
        .sensoryFeedback(.impact(weight: .light, intensity: 0.5), trigger: untickCount)
        .sensoryFeedback(.success, trigger: p.complete) { _, new in new }
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Menu {
                    Button("Untick everything", systemImage: "arrow.uturn.backward") {
                        model.apply { Ops.uncheckAll($0, listId: list.id) }
                    }
                    Button("Edit this list", systemImage: "pencil", action: onEdit)
                    Button("Stop without saving", systemImage: "xmark", role: .destructive) { confirmDiscard = true }
                } label: {
                    Image(systemName: "ellipsis.circle")
                        .accessibilityLabel("More")
                }
            }
        }
        .toolbarBackground(look.bg, for: .navigationBar)
        .toolbarColorScheme(emergency ? .dark : nil, for: .navigationBar)
        .navigationBarTitleDisplayMode(.inline)
        .tint(emergency ? Theme.signal : Theme.tangerine)
        .onAppear {
            settled = run.checked
            UIApplication.shared.isIdleTimerDisabled = true
        }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
        .task(id: run.checked) {
            // Ticked items sink to the bottom of their group a moment after the tick, so the row under a thumb never
            // jumps. With VoiceOver on, rows stay put.
            try? await Task.sleep(for: .milliseconds(650))
            withAnimation(.snappy) { settled = run.checked }
        }
        .alert("Finish with \(p.total - p.done) left?", isPresented: $confirmFinish) {
            Button("Finish", action: finish)
            Button("Keep going", role: .cancel) {}
        } message: {
            Text("This run goes into history as \(p.done) of \(p.total), and the list resets for next time.")
        }
        .alert("Stop without saving?", isPresented: $confirmDiscard) {
            Button("Stop", role: .destructive) {
                model.apply { Ops.discardRun($0, listId: list.id) }
                onClose()
            }
            Button("Keep going", role: .cancel) {}
        } message: {
            Text("The ticks are cleared and nothing goes into history.")
        }
    }

    @ViewBuilder
    private func header(_ run: Run, _ p: RunProgress, _ look: RunLook) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            if emergency {
                Text("Evacuate")
                    .font(.system(size: 44, weight: .heavy))
                    .foregroundStyle(look.fg)
                Text(list.name)
                    .font(.title3.weight(.semibold))
                    .foregroundStyle(look.dim)
            } else {
                Text(run.name.isEmpty ? list.name : run.name)
                    .font(.system(size: 34, weight: .bold))
                    .foregroundStyle(look.fg)
                let sub = [run.name.isEmpty ? nil : list.name, run.date.map { Format.longDate($0) }].compactMap { $0 }
                if !sub.isEmpty {
                    Text(sub.joined(separator: " · "))
                        .font(.headline)
                        .foregroundStyle(look.dim)
                }
            }
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                Text("\(p.done)")
                    .font(.system(size: 56, weight: .heavy).monospacedDigit())
                    .foregroundStyle(look.fg)
                    .contentTransition(.numericText())
                    .animation(.snappy, value: p.done)
                Text("of \(p.total) \(emergency ? "done" : "ticked")")
                    .font(.title3.weight(.semibold))
                    .foregroundStyle(look.dim)
            }
            .padding(.top, 12)
            .accessibilityElement(children: .combine)
            ProgressBar(fraction: p.fraction, fill: p.complete ? look.tickFill : look.accent, track: look.track,
                        height: emergency ? 18 : 14)
                .padding(.bottom, 12)
        }
        .padding(.horizontal, 20)
        .padding(.top, 8)
    }

    @ViewBuilder
    private func rows(_ run: Run, _ look: RunLook) -> some View {
        let numbers = Dictionary(uniqueKeysWithValues: list.sections.flatMap(\.items).enumerated().map { ($1.id, $0 + 1) })
        ForEach(list.sections) { section in
            let ids = section.items.map(\.id)
            let doneHere = ids.filter { run.checked.contains($0) }.count
            let showHeader = (!section.title.isEmpty || list.sections.count > 1) && !section.items.isEmpty
            let ordered = (emergency || voiceOver) ? section.items
                : section.items.filter { !settled.contains($0.id) } + section.items.filter { settled.contains($0.id) }
            Section {
                ForEach(ordered) { item in
                    TickRow(
                        item: item, checked: run.checked.contains(item.id), number: emergency ? numbers[item.id] : nil,
                        look: look, big: emergency
                    ) {
                        if run.checked.contains(item.id) { untickCount += 1 } else { tickCount += 1 }
                        model.apply { Ops.toggle($0, listId: list.id, itemId: item.id) }
                    }
                }
            } header: {
                if showHeader {
                    SectionHeader(title: section.title.isEmpty ? "Other" : section.title, done: doneHere,
                                  total: ids.count, look: look)
                }
            }
        }
    }

    private func finishBar(_ p: RunProgress, _ look: RunLook) -> some View {
        Button {
            if p.complete { finish() } else { confirmFinish = true }
        } label: {
            Text(p.complete ? "Finish and reset" : "Finish with \(p.total - p.done) left")
                .font(.system(size: emergency ? 20 : 17, weight: .semibold))
                .frame(maxWidth: .infinity)
                .padding(.vertical, emergency ? 20 : 16)
                .foregroundStyle(p.complete ? Theme.ink : look.fg)
                .background(p.complete ? look.tickFill : look.barButton, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
        }
        .buttonStyle(PressScale())
        .padding(.horizontal, 20)
        .padding(.vertical, 12)
        .background(look.bg.opacity(0.96))
    }

    private func finish() {
        model.apply { Ops.finishRun($0, listId: list.id, now: millis(), id: randomId()) }
        onClose()
    }
}

/// Colours for a run screen: the list's own colour on the normal background, or yellow on black for emergencies.
struct RunLook {
    let bg: Color
    let fg: Color
    let dim: Color
    let accent: Color
    let tickFill: Color
    let ring: Color
    let track: Color
    let barButton: Color

    init(emergency: Bool, hue: Color) {
        if emergency {
            bg = .black
            fg = .white
            dim = Color(white: 0.74)
            accent = Theme.signal
            tickFill = Theme.signal
            ring = .white
            track = Color(white: 0.2)
            barButton = Color(white: 0.15)
        } else {
            bg = Color(.systemBackground)
            fg = .primary
            dim = .secondary
            accent = hue
            tickFill = Theme.lime
            ring = Color(.systemGray)
            track = Color(.systemGray5)
            barButton = Color(.secondarySystemBackground)
        }
    }
}

private struct ProgressBar: View {
    let fraction: Double
    let fill: Color
    let track: Color
    let height: CGFloat

    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule().fill(track)
                Capsule().fill(fill)
                    .frame(width: max(fraction > 0 ? height : 0, geo.size.width * fraction))
            }
        }
        .frame(height: height)
        .animation(.spring(response: 0.4, dampingFraction: 0.8), value: fraction)
        .accessibilityHidden(true)
    }
}

private struct SectionHeader: View {
    let title: String
    let done: Int
    let total: Int
    let look: RunLook

    var body: some View {
        let complete = total > 0 && done >= total
        HStack(spacing: 8) {
            Text(title)
                .font(.title3.weight(.bold))
                .foregroundStyle(look.fg)
            if complete {
                Image(systemName: "checkmark")
                    .font(.caption.weight(.heavy))
                    .foregroundStyle(Theme.ink)
                    .frame(width: 22, height: 22)
                    .background(look.tickFill, in: Circle())
                    .transition(.scale.combined(with: .opacity))
                    .accessibilityLabel("Group done")
            }
            Spacer()
            Text("\(done)/\(total)")
                .font(.headline.monospacedDigit())
                .foregroundStyle(complete ? look.fg : look.dim)
        }
        .animation(.spring(response: 0.35, dampingFraction: 0.55), value: complete)
        .padding(.horizontal, 20)
        .padding(.vertical, 10)
        .background(look.bg)
    }
}

private struct TickRow: View {
    let item: Item
    let checked: Bool
    let number: Int?
    let look: RunLook
    let big: Bool
    let onToggle: () -> Void

    var body: some View {
        HStack(alignment: .top, spacing: 14) {
            if let number {
                Text("\(number)")
                    .font(.system(size: 24, weight: .heavy).monospacedDigit())
                    .foregroundStyle(checked ? look.dim : look.accent)
                    .frame(minWidth: 30, alignment: .trailing)
            }
            ZStack {
                Circle()
                    .strokeBorder(checked ? look.tickFill : look.ring, lineWidth: 2.5)
                    .background(Circle().fill(checked ? look.tickFill : .clear))
                if checked {
                    Image(systemName: "checkmark")
                        .font(.system(size: big ? 18 : 14, weight: .heavy))
                        .foregroundStyle(Theme.ink)
                        .transition(.scale)
                }
            }
            .frame(width: big ? 34 : 28, height: big ? 34 : 28)
            .animation(.spring(response: 0.3, dampingFraction: 0.5), value: checked)
            VStack(alignment: .leading, spacing: 4) {
                Text(item.text)
                    .font(big ? .system(size: 24, weight: .semibold) : .body)
                    .foregroundStyle(checked ? look.dim.opacity(0.7) : look.fg)
                    .strikethrough(checked && !big, color: look.dim)
                if !item.note.isEmpty {
                    NoteText(note: item.note, look: look)
                }
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 20)
        .padding(.vertical, big ? 16 : 11)
        .contentShape(Rectangle())
        .onTapGesture(perform: onToggle)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isButton)
        .accessibilityValue(checked ? "Ticked" : "Not ticked")
        .accessibilityAction(named: checked ? "Untick" : "Tick", onToggle)
    }
}

/// A note under an item. A note that is a web address opens it; anything else is plain text.
private struct NoteText: View {
    let note: String
    let look: RunLook

    var body: some View {
        if let url = URL(string: note), let scheme = url.scheme?.lowercased(), scheme == "https" || scheme == "http",
           url.host != nil {
            Link(destination: url) {
                Label(url.host ?? note, systemImage: "link")
                    .font(.subheadline)
                    .lineLimit(1)
            }
            .foregroundStyle(look.accent)
        } else {
            Text(note)
                .font(.subheadline)
                .foregroundStyle(look.dim)
        }
    }
}

private struct Celebration: View {
    let emergency: Bool
    let title: String
    let detail: String
    let onFinish: () -> Void
    let onKeep: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(emergency ? "Everything's done. Go." : "All ticked off.")
                .font(.system(size: 32, weight: .heavy))
            Text("\(title) · \(detail)")
                .font(.headline)
                .opacity(0.75)
            Button(action: onFinish) {
                Text("Finish and reset")
                    .font(.system(size: 18, weight: .semibold))
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 16)
                    .foregroundStyle(.white)
                    .background(Theme.ink, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
            }
            .padding(.top, 8)
            Button(action: onKeep) {
                Text("Keep it open")
                    .font(.system(size: 16, weight: .medium))
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
            }
        }
        .foregroundStyle(Theme.ink)
        .padding(24)
        .background(emergency ? Theme.signal : Theme.lime, in: RoundedRectangle(cornerRadius: 30, style: .continuous))
        .padding(12)
    }
}

private struct NotRunning: View {
    let list: Checklist
    let onStart: () -> Void

    var body: some View {
        ContentUnavailableView {
            Label(list.name, systemImage: Theme.symbol(list.icon))
        } description: {
            Text("\(list.itemCount) items, ready to go.")
        } actions: {
            Button("Start", action: onStart)
                .buttonStyle(.borderedProminent)
        }
    }
}
