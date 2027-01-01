//
//  WindowTestCase.swift
//  PayslipMaxTests
//
//  What the tests about windows over the app share. They need the real app process: the Kotlin/Native test process has no window scene.
//

import XCTest
import UIKit

@MainActor
class WindowTestCase: XCTestCase {

    private(set) var composeWindow: UIWindow?

    var scene: UIWindowScene {
        get throws { try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first) }
    }

    /// The one window iOS opens by itself: for the keyboard, whenever its keyboard service (another process) says so. It stays until the app ends.
    private let keyboardWindowClass = "UITextEffectsWindow"

    /// Every window on screen except iOS's own for the keyboard, so a window of any other kind left over the app is still found.
    var openWindows: [UIWindow] {
        get throws { try scene.windows.filter { !$0.isHidden && String(describing: type(of: $0)) != keyboardWindowClass } }
    }

    /// A key window above the app's, as Compose's window for a sheet is.
    func openComposeLikeWindow() throws {
        let window = UIWindow(windowScene: try scene)
        window.windowLevel = .alert + 1
        window.rootViewController = UIViewController()
        window.makeKeyAndVisible()
        composeWindow = window
    }

    /// What Compose does when its last sheet closes.
    func closeComposeLikeWindow() {
        composeWindow?.rootViewController = nil
        composeWindow?.isHidden = true
        composeWindow = nil
    }

    func wait(_ what: String, until condition: () throws -> Bool) rethrows {
        let deadline = Date().addingTimeInterval(10)
        while Date() < deadline {
            if try condition() { return }
            RunLoop.current.run(until: Date().addingTimeInterval(0.05))
        }
        XCTFail("timed out: \(what)")
    }
}
