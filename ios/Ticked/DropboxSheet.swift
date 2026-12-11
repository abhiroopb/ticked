import SwiftUI

/// Connect, check or stop the Dropbox backup. Only reachable in builds that carry a Dropbox app key.
struct DropboxSheet: View {
    let backup: DropboxBackup
    /// Closes the sheet, with a line for the home screen to show, or nil.
    let done: (String?) -> Void

    @Environment(\.openURL) private var openURL
    @State private var code = ""
    @State private var busy = false
    @State private var problem: String?

    var body: some View {
        NavigationStack {
            Form {
                if backup.connected { connectedBody } else { connectBody }
            }
            .navigationTitle(backup.connected ? "Dropbox backup is on" : backup.needsReconnect ? "Connect Dropbox again" : "Back up to Dropbox")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(backup.connected ? "Close" : "Cancel") { done(nil) }.disabled(busy)
                }
            }
        }
        .interactiveDismissDisabled(busy)
    }

    @ViewBuilder private var connectedBody: some View {
        Section {
            Text("Ticked saves your lists to Apps › Ticked Backup in your Dropbox two minutes after each change, or as soon as you leave the app. Changes made offline go up when you're back online and open Ticked.")
            if let at = backup.lastAt {
                Text("Last backup: \(at.formatted(.dateTime.weekday(.abbreviated).month(.abbreviated).day().hour().minute())).")
                    .font(.body.weight(.semibold))
            } else {
                Text(backup.uploading ? "Backing up now…" : "No backup yet.").font(.body.weight(.semibold))
            }
            if backup.paused {
                Text("Automatic backups are paused because Ticked started fresh, so they can't overwrite your last good copy. Restore a backup, or tap Back up now to save what's here.")
                    .foregroundStyle(Theme.alarm)
            }
            if let error = backup.lastError {
                Text(backup.retrying ? "The last try didn't work: \(error). Ticked tries again by itself." : "The last try didn't work: \(error).")
                    .foregroundStyle(Theme.alarm)
            }
        }
        Section {
            Button("Back up now", systemImage: "arrow.up.circle") {
                backup.backupNow()
                done("Backing up to Dropbox.")
            }
            .disabled(backup.uploading)
            Button("Turn off Dropbox backup", systemImage: "xmark.circle", role: .destructive) {
                busy = true
                Task {
                    await backup.disconnect()
                    busy = false
                    done("Dropbox disconnected. Backups already there stay.")
                }
            }
        }
    }

    @ViewBuilder private var connectBody: some View {
        Section {
            Text(backup.needsReconnect
                ? "Dropbox backup stopped because its sign-in no longer works. Your backups in Dropbox are safe. Connect again to carry on."
                : "Ticked can keep a copy of your lists in your Dropbox, in Apps › Ticked Backup, a couple of minutes after each change. It can see only that folder. Each device keeps one file a day, the newest 30.")
        }
        Section("1. Open Dropbox, tap Continue if it warns that the app is new, then tap Allow") {
            Button("Open Dropbox", systemImage: "safari") {
                if let url = backup.authorizeURL() {
                    openURL(url)
                } else if backup.preview {
                    problem = "This is a preview build with no Dropbox app key."
                } else {
                    problem = "Dropbox could not be opened. Try again."
                }
            }
        }
        Section("2. Copy the code Dropbox shows and paste it here") {
            TextField("Code from Dropbox", text: $code)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .submitLabel(.done)
                .disabled(!backup.started || busy)
                .onChange(of: code) { problem = nil }
            Button(busy ? "Connecting…" : "Connect") {
                busy = true
                problem = nil
                Task {
                    let error = await backup.connect(code: code)
                    busy = false
                    if let error {
                        problem = error
                    } else {
                        code = ""
                        done(backup.paused ? "Dropbox connected. Restore a backup or tap Back up now to start backups." : "Dropbox connected. Your first backup goes up now.")
                    }
                }
            }
            .disabled(!backup.started || code.trimmingCharacters(in: .whitespaces).isEmpty || busy)
            if let problem {
                Text(problem).foregroundStyle(Theme.alarm)
            }
        }
    }
}
