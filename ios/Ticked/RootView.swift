import SwiftUI
import TickedKit

/// Where the app can go from home.
enum Route: Hashable {
    case run(String)
    case edit(String)
    case history
}

/// iPhone: one navigation stack. iPad (regular width): home on the left and the open list on the right.
struct RootView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.horizontalSizeClass) private var sizeClass
    @State private var path: [Route] = []
    @State private var detail: Route?

    var body: some View {
        Group {
            if sizeClass == .regular {
                HStack(spacing: 0) {
                    NavigationStack {
                        HomeView(open: { detail = $0 }, selectedListId: selectedListId)
                            .navigationDestination(for: Route.self) { destination($0) }
                    }
                    .frame(width: 400)
                    Divider().ignoresSafeArea()
                    NavigationStack {
                        if let detail, isValid(detail) {
                            destination(detail)
                                .id(detail)
                        } else {
                            PickAList()
                        }
                    }
                    .frame(maxWidth: .infinity)
                }
            } else {
                NavigationStack(path: $path) {
                    HomeView(open: { path.append($0) }, selectedListId: nil)
                        .navigationDestination(for: Route.self) { destination($0) }
                }
            }
        }
        .onChange(of: model.pendingRoute) { _, route in
            guard let route else { return }
            model.pendingRoute = nil
            if sizeClass == .regular { detail = route } else { path = [route] }
        }
        .onAppear {
            if let route = model.pendingRoute {
                model.pendingRoute = nil
                if sizeClass == .regular { detail = route } else { path = [route] }
            }
        }
    }

    private var selectedListId: String? {
        switch detail {
        case .run(let id), .edit(let id): return id
        default: return nil
        }
    }

    private func isValid(_ route: Route) -> Bool {
        switch route {
        case .run(let id), .edit(let id): return model.data.list(id) != nil
        case .history: return true
        }
    }

    @ViewBuilder
    private func destination(_ route: Route) -> some View {
        switch route {
        case .run(let id):
            if let list = model.data.list(id) {
                RunView(list: list, run: model.data.runFor(id), onEdit: { open(.edit(id)) }, onClose: { close() })
            } else {
                GoneView()
            }
        case .edit(let id):
            if let list = model.data.list(id) {
                EditView(list: list, onDeleted: { close() })
            } else {
                GoneView()
            }
        case .history:
            HistoryView()
        }
    }

    private func open(_ route: Route) {
        if sizeClass == .regular { detail = route } else { path.append(route) }
    }

    private func close() {
        if sizeClass == .regular { detail = nil } else if !path.isEmpty { path.removeLast() }
    }
}

private struct PickAList: View {
    var body: some View {
        ContentUnavailableView("Pick a list", systemImage: "checklist", description: Text("Start or resume a list on the left."))
    }
}

private struct GoneView: View {
    var body: some View {
        ContentUnavailableView("This list was deleted", systemImage: "trash")
    }
}
