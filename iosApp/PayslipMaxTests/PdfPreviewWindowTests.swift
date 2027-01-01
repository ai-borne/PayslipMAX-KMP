//
//  PdfPreviewWindowTests.swift
//  PayslipMaxTests
//
//  History > View Original fetches the PDF while Compose is closing the action sheet, so the preview is presented while Compose's
//  temporary window is still the key window, and goes with it when Compose drops that window. These tests open such a window, show the
//  preview, then drop the window the way Compose does. They need the real app process: the Kotlin/Native test process has no window scene.
//

import XCTest
import UIKit
import QuickLook
import composeApp
@testable import PayslipMax

@MainActor
final class PdfPreviewWindowTests: WindowTestCase {

    /// The preview on screen, wherever it was presented from: only a visible window counts.
    private var preview: QLPreviewController? {
        get throws {
            try scene.windows.filter { !$0.isHidden }.lazy.compactMap { $0.rootViewController?.presentedViewController as? QLPreviewController }.first
        }
    }

    private let fileName = "PayslipMax-test.pdf"
    private var filePath: String { NSTemporaryDirectory() + fileName }

    private func openPreview(named name: String? = nil) {
        let pdf = UIGraphicsPDFRenderer(bounds: CGRect(x: 0, y: 0, width: 200, height: 200)).pdfData { $0.beginPage() }
        PdfPreviewPresenter.present(bytes: pdf.toKotlinByteArray(), name: name ?? fileName)
    }

    /// What QuickLook does when the user taps Done: it dismisses itself, then tells its delegate.
    private func closePreview() throws {
        let preview = try XCTUnwrap(try preview)
        preview.dismiss(animated: false)
        preview.delegate?.previewControllerDidDismiss?(preview)
    }

    override func tearDown() async throws {
        closeComposeLikeWindow()
        if try preview != nil { try closePreview() }
    }

    func test_thePreviewOutlivesTheComposeSheetItWasOpenedFrom() throws {
        try openComposeLikeWindow()

        openPreview()
        try wait("the preview opens") { try preview != nil }
        closeComposeLikeWindow()
        RunLoop.current.run(until: Date().addingTimeInterval(1))

        XCTAssertNotNil(try preview, "closing the sheet the tap came from must not take the preview with it")
    }

    func test_thePreviewIsAboveAComposeSheetThatStaysOpen() throws {
        try openComposeLikeWindow()

        openPreview()
        try wait("the preview opens") { try preview != nil }

        let window = try XCTUnwrap(try preview?.presentingViewController?.view.window)
        let compose = try XCTUnwrap(composeWindow)
        XCTAssertTrue(window === compose || window.windowLevel > compose.windowLevel, "a preview under an open sheet cannot be seen or used")
        try closePreview()
    }

    func test_closingThePreviewDeletesThePrivateCopyAndLeavesNoWindowOverTheApp() throws {
        let before = try openWindows
        openPreview()
        try wait("the preview opens") { try preview != nil }
        XCTAssertTrue(FileManager.default.fileExists(atPath: filePath), "the preview reads the file while it is open")

        try closePreview()

        XCTAssertFalse(FileManager.default.fileExists(atPath: filePath), "a payslip PDF must not stay in the temporary folder")
        try wait("no window is left over the app") { try openWindows == before }
        let key = try XCTUnwrap(try scene.windows.first(where: \.isKeyWindow), "the app can take input again")
        XCTAssertEqual(key.windowLevel, .normal, "the app's own window is key again")
    }

    func test_aNameThatClimbsOutOfTheTemporaryFolderIsKeptInside() throws {
        let escaped = (NSTemporaryDirectory() as NSString).deletingLastPathComponent + "/PayslipMax-escaped.pdf"
        defer { try? FileManager.default.removeItem(atPath: escaped) }

        openPreview(named: "../PayslipMax-escaped.pdf")
        try wait("the preview opens") { try preview != nil }

        XCTAssertFalse(FileManager.default.fileExists(atPath: escaped), "a name from a restored backup must not write outside the temporary folder")
        XCTAssertTrue(FileManager.default.fileExists(atPath: NSTemporaryDirectory() + "PayslipMax-escaped.pdf"))
        try closePreview()
    }
}
