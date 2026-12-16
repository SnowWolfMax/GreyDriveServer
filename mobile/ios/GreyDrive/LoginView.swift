import SwiftUI

struct LoginView: View {
    var onLogin: () -> Void

    @State private var server = "http://127.0.0.1:20020"
    @State private var username = "demo"
    @State private var password = ""
    @State private var error = ""
    @State private var busy = false

    var body: some View {
        ZStack {
            LinearGradient(
                colors: [Theme.bg, Color(red: 0.067, green: 0.102, blue: 0.169), Color(red: 0.082, green: 0.075, blue: 0.153)],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            )
            .ignoresSafeArea()

            VStack(spacing: 14) {
                Text("G")
                    .font(.system(size: 24, weight: .bold))
                    .foregroundStyle(.white)
                    .frame(width: 52, height: 52)
                    .background(
                        LinearGradient(colors: [Theme.brand, Theme.brand2], startPoint: .topLeading, endPoint: .bottomTrailing)
                    )
                    .clipShape(RoundedRectangle(cornerRadius: 14))

                Text("GreyDrive").font(.system(size: 22, weight: .bold)).foregroundStyle(Theme.ink)
                Text("登录到你的私有云盘").font(.system(size: 12)).foregroundStyle(Theme.sub)

                TextField("服务器地址", text: $server)
                    .textFieldStyle(.roundedBorder)
                    .autocorrectionDisabled()
                    .textInputAutocapitalization(.never)

                TextField("用户名", text: $username)
                    .textFieldStyle(.roundedBorder)
                    .autocorrectionDisabled()
                    .textInputAutocapitalization(.never)

                SecureField("密码", text: $password)
                    .textFieldStyle(.roundedBorder)

                if !error.isEmpty {
                    Text(error)
                        .font(.system(size: 12))
                        .foregroundStyle(Color(red: 1, green: 0.545, blue: 0.545))
                        .frame(maxWidth: .infinity, alignment: .leading)
                }

                Button {
                    guard !server.isEmpty, !username.isEmpty, !password.isEmpty else {
                        error = "请填写服务器地址、用户名和密码"
                        return
                    }
                    busy = true
                    error = ""
                    // TODO: call APIClient.login and persist the token in Keychain.
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) {
                        busy = false
                        onLogin()
                    }
                } label: {
                    Text(busy ? "登录中…" : "登录")
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(Theme.brand)
                        .foregroundStyle(.white)
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                }
                .disabled(busy)

                Text("登录令牌由系统加密保存在本机")
                    .font(.system(size: 10))
                    .foregroundStyle(Theme.sub.opacity(0.6))
            }
            .padding(28)
            .frame(maxWidth: 380)
            .background(Theme.panel.opacity(0.9))
            .clipShape(RoundedRectangle(cornerRadius: 16))
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(Theme.line, lineWidth: 1))
            .padding(24)
        }
    }
}
