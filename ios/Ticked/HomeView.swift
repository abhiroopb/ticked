import SwiftUI
import TickedKit

/// The home screen: the emergency button, every list with its progress, and the runs finished lately.
struct HomeView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    if let emergency = model.data.emergencyList() {
                        EmergencyButton(list: emergency)
                    }
                    if model.data.lists.isEmpty {
                        EmptyHome()
                    } else {
                        ForEach(model.data.lists) { list in
                            ListCard(list: list, run: model.data.runFor(list.id))
                        }
                    }
                    if !model.data.history.isEmpty {
                        Text("Done lately")
                            .font(.title3.weight(.bold))
                            .padding(.top, 8)
                        ForEach(model.data.history) { entry in
                            HistoryRow(entry: entry)
                        }
                    }
                }
                .padding(.horizontal, 20)
                .padding(.bottom, 32)
            }
            .navigationTitle("Ticked")
        }
    }
}

private struct EmergencyButton: View {
    let list: Checklist

    var body: some View {
        HStack(spacing: 14) {
            Image(systemName: Theme.symbol(list.icon))
                .font(.title.weight(.bold))
            VStack(alignment: .leading, spacing: 2) {
                Text(list.name.uppercased())
                    .font(.title2.weight(.heavy))
                Text("\(list.itemCount) steps")
                    .font(.subheadline.weight(.semibold))
                    .opacity(0.85)
            }
            Spacer()
            Image(systemName: "chevron.right")
                .font(.headline.weight(.bold))
        }
        .foregroundStyle(.white)
        .padding(20)
        .frame(maxWidth: .infinity)
        .background(Theme.alarm, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
        .accessibilityElement(children: .combine)
        .accessibilityLabel("Start \(list.name)")
    }
}

private struct ListCard: View {
    let list: Checklist
    let run: Run?

    var body: some View {
        let progress = progressOf(list, run)
        let color = Theme.listColor(list.color)
        HStack(spacing: 14) {
            Image(systemName: Theme.symbol(list.icon))
                .font(.title2.weight(.semibold))
                .foregroundStyle(.white)
                .frame(width: 52, height: 52)
                .background(color, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            VStack(alignment: .leading, spacing: 4) {
                Text(list.name)
                    .font(.headline)
                if let run {
                    Text(run.name.isEmpty ? "In progress" : run.name)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                    ProgressView(value: progress.fraction)
                        .tint(color)
                } else {
                    Text("\(list.itemCount) items")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
            }
            Spacer(minLength: 8)
            if run != nil {
                Text("\(progress.done)/\(progress.total)")
                    .font(.subheadline.monospacedDigit().weight(.semibold))
                    .foregroundStyle(.secondary)
            }
        }
        .padding(16)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
    }
}

private struct HistoryRow: View {
    let entry: HistoryEntry

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: Theme.symbol(entry.icon))
                .foregroundStyle(.secondary)
                .frame(width: 28)
            VStack(alignment: .leading, spacing: 2) {
                Text(entry.name.isEmpty ? entry.listName : "\(entry.listName) · \(entry.name)")
                    .font(.subheadline.weight(.semibold))
                Text(Date(timeIntervalSince1970: Double(entry.finishedAt) / 1000), format: .dateTime.month().day())
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
            Spacer()
            Text("\(entry.done) of \(entry.total)")
                .font(.footnote.monospacedDigit())
                .foregroundStyle(.secondary)
        }
        .padding(.vertical, 4)
    }
}

private struct EmptyHome: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        VStack(spacing: 16) {
            Image(systemName: "checklist")
                .font(.system(size: 48, weight: .semibold))
                .foregroundStyle(Theme.tangerine)
            Text("No lists yet")
                .font(.title2.weight(.bold))
            Text("Write your own, or try three made-up lists to see how it works.")
                .multilineTextAlignment(.center)
                .foregroundStyle(.secondary)
            Button("Try the sample lists") {
                model.apply { Ops.addSamples($0, Samples.lists()) }
            }
            .buttonStyle(.borderedProminent)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 48)
    }
}
