import SwiftUI
import TickedKit

/// Every finished run, newest first.
struct HistoryView: View {
    @Environment(AppModel.self) private var model
    @State private var confirmClear = false

    var body: some View {
        List {
            if model.data.history.isEmpty {
                Text("Finished runs show up here.")
                    .foregroundStyle(.secondary)
            }
            ForEach(model.data.history) { entry in
                HistoryRow(entry: entry)
            }
        }
        .navigationTitle("Past runs")
        .toolbar {
            if !model.data.history.isEmpty {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Clear") { confirmClear = true }
                }
            }
        }
        .alert("Clear past runs?", isPresented: $confirmClear) {
            Button("Clear", role: .destructive) { model.apply { Ops.clearHistory($0) } }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("Your lists stay. Only the record of finished runs is removed.")
        }
    }
}
