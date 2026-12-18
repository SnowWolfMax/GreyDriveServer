import SwiftUI

struct FileItem: Identifiable {
    let id = UUID()
    let name: String
    let size: String
    let date: String
    let folder: Bool
}

struct FileListView: View {
    var onLogout: () -> Void

    @State private var items: [FileItem] = [
        FileItem(name: "项目资料", size: "—", date: "2026-11-16 18:22", folder: true),
        FileItem(name: "设计资源", size: "—", date: "2026-11-15 09:41", folder: true),
        FileItem(name: "CloudLith 设计说明.pdf", size: "2.4 MB", date: "2026-11-16 17:05", folder: false),
        FileItem(name: "接口清单-v3.xlsx", size: "88 KB", date: "2026-11-16 11:30", folder: false),
        FileItem(name: "产品演示.mp4", size: "128.6 MB", date: "2026-11-14 20:12", folder: false),
    ]

    var body: some View {
        NavigationStack {
            List {
                ForEach(items) { item in
                    HStack(spacing: 12) {
                        Text(item.folder ? "DIR" : "FILE")
                            .font(.system(size: 9, weight: .bold))
                            .foregroundStyle(item.folder ? Theme.brand2 : Theme.brand)
                            .frame(width: 36, height: 36)
                            .background((item.folder ? Theme.brand2 : Theme.brand).opacity(0.15))
                            .clipShape(RoundedRectangle(cornerRadius: 9))

                        VStack(alignment: .leading, spacing: 3) {
                            Text(item.name).font(.system(size: 14)).foregroundStyle(Theme.ink)
                            Text("\(item.size)  ·  \(item.date)").font(.system(size: 11)).foregroundStyle(Theme.sub)
                        }
                    }
                    .listRowBackground(Theme.bg)
                }
            }
            .scrollContentBackground(.hidden)
            .background(Theme.bg)
            .navigationTitle("全部文件")
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("退出", role: .destructive) { onLogout() }
                }
            }
        }
    }
}
