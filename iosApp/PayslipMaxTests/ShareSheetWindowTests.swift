//
//  ShareSheetWindowTests.swift
//  PayslipMaxTests
//
//  Compose draws every sheet and dialog in a window of its own, makes it the key window, and drops it when the sheet closes. The rule
//  card preview closes as soon as its image is handed over, so a share sheet presented from the key window died with it (seen on
//  iPhone: the image was made, then nothing). These tests share the way the app does and then drop the window the way Compose does.
//  They need the real app process: the Kotlin/Native test process has no window scene.
//

import XCTest
import UIKit
import composeApp
@testable import PayslipMax

@MainActor
final class ShareSheetWindowTests: XCTestCase {

    private let imageName = "PayslipMax-rule.png"
    private var imagePath: String { NSTemporaryDirectory() + imageName }
    private var composeWindow: UIWindow?

    private var scene: UIWindowScene {
        get throws { try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first) }
    }

    /// The share sheet on screen, wherever it was presented from: only a visible window counts.
    private var shareSheet: UIActivityViewController? {
        get throws {
            try scene.windows.filter { !$0.isHidden }.lazy.compactMap { $0.rootViewController?.presentedViewController as? UIActivityViewController }.first
        }
    }

    /// A key window above the app's, as Compose's window for a sheet is.
    private func openComposeLikeWindow() throws {
        let window = UIWindow(windowScene: try scene)
        window.windowLevel = .alert + 1
        window.rootViewController = UIViewController()
        window.makeKeyAndVisible()
        composeWindow = window
    }

    /// What Compose does when its last sheet closes.
    private func closeComposeLikeWindow() {
        composeWindow?.rootViewController = nil
        composeWindow?.isHidden = true
        composeWindow = nil
    }

    private func wait(_ what: String, until condition: () throws -> Bool) rethrows {
        let deadline = Date().addingTimeInterval(10)
        while Date() < deadline {
            if try condition() { return }
            RunLoop.current.run(until: Date().addingTimeInterval(0.05))
        }
        XCTFail("timed out: \(what)")
    }

    private func shareCardImage() {
        let png = Data([0x89, 0x50, 0x4E, 0x47]).toKotlinByteArray()
        _ = IosCardImageShareKt.provideCardImageShare().share(png: png, caption: "Title")
    }

    private func closeShareSheet() throws {
        let sheet = try XCTUnwrap(try shareSheet)
        sheet.dismiss(animated: false)
        try wait("the share sheet closes") { try shareSheet == nil }
    }

    override func tearDown() async throws {
        closeComposeLikeWindow()
        try shareSheet?.dismiss(animated: false)
        try? FileManager.default.removeItem(atPath: imagePath)
    }

    func test_theShareSheetOutlivesTheComposeSheetItWasOpenedFrom() throws {
        try openComposeLikeWindow()

        shareCardImage()
        try wait("the share sheet opens") { try shareSheet != nil }
        closeComposeLikeWindow()
        RunLoop.current.run(until: Date().addingTimeInterval(1))

        XCTAssertNotNil(try shareSheet, "closing the preview must not take the share sheet with it")
        XCTAssertTrue(FileManager.default.fileExists(atPath: imagePath), "the image is there while the share sheet can still read it")
        try closeShareSheet()
    }

    func test_theShareSheetIsAboveAComposeSheetThatStaysOpen() throws {
        try openComposeLikeWindow()

        shareCardImage()
        try wait("the share sheet opens") { try shareSheet != nil }

        let window = try XCTUnwrap(try shareSheet?.presentingViewController?.view.window)
        let compose = try XCTUnwrap(composeWindow)
        XCTAssertTrue(window === compose || window.windowLevel > compose.windowLevel, "a share sheet under an open sheet cannot be seen or used")
        try closeShareSheet()
    }

    func test_closingTheShareSheetDeletesTheImageAndLeavesNoWindowOverTheApp() throws {
        let before = try scene.windows.filter { !$0.isHidden }.count
        try openComposeLikeWindow()
        shareCardImage()
        try wait("the share sheet opens") { try shareSheet != nil }
        closeComposeLikeWindow()

        try closeShareSheet()

        wait("the image is deleted") { !FileManager.default.fileExists(atPath: imagePath) }
        try wait("no window is left over the app") { try scene.windows.filter { !$0.isHidden }.count == before }
        let key = try XCTUnwrap(try scene.windows.first(where: \.isKeyWindow), "the app can take input again")
        XCTAssertEqual(key.windowLevel, .normal, "the app's own window is key again")
    }
}
