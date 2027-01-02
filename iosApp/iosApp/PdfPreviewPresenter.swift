import UIKit
import QuickLook
import composeApp

class PDFPreviewItem: NSObject, QLPreviewItem {
    var previewItemURL: URL?
    var previewItemTitle: String?

    init(url: URL, title: String) {
        self.previewItemURL = url
        self.previewItemTitle = title
    }
}

class PDFPreviewDataSource: NSObject, QLPreviewControllerDataSource {
    let item: QLPreviewItem

    init(item: QLPreviewItem) {
        self.item = item
    }

    func numberOfPreviewItems(in controller: QLPreviewController) -> Int {
        return 1
    }

    func previewController(_ controller: QLPreviewController, previewItemAt index: Int) -> QLPreviewItem {
        return item
    }
}

private enum PreviewKeys {
    static var dataSource: UInt8 = 0
    static var session: UInt8 = 1
}

/// Lives as long as the preview is up: QuickLook holds its delegate weakly, and the window and the private copy of the PDF must be let go
/// of exactly once, when the user closes the preview. The copy is Kotlin's (`OpenedPdfCopies`), which deletes it when told.
final class PdfPreviewSession: NSObject, QLPreviewControllerDelegate {
    private let ownWindow: OwnWindow
    private let onClosed: () -> Void

    init(ownWindow: OwnWindow, onClosed: @escaping () -> Void) {
        self.ownWindow = ownWindow
        self.onClosed = onClosed
    }

    func previewControllerDidDismiss(_ controller: QLPreviewController) {
        ownWindow.close()
        onClosed()
    }
}

/// Opens a payslip's original PDF in QuickLook. History > View Original reaches this the moment its Compose sheet starts to close, so the
/// preview gets a window of its own (the one `IosSharePresenter` uses), never the key window, which is Compose's and goes with its sheet.
enum PdfPreviewPresenter {
    /// Shows the PDF at `path` under its file name. `onClosed` runs once: when the preview has closed, or at once when it cannot open.
    static func present(path: String, onClosed: @escaping () -> Void) {
        guard let ownWindow = OwnWindowKt.openOwnWindow() else { return onClosed() }
        let fileURL = URL(fileURLWithPath: path)
        let previewVC = QLPreviewController()
        let dataSource = PDFPreviewDataSource(item: PDFPreviewItem(url: fileURL, title: fileURL.lastPathComponent))
        let session = PdfPreviewSession(ownWindow: ownWindow, onClosed: onClosed)
        objc_setAssociatedObject(previewVC, &PreviewKeys.dataSource, dataSource, .OBJC_ASSOCIATION_RETAIN_NONATOMIC)
        objc_setAssociatedObject(previewVC, &PreviewKeys.session, session, .OBJC_ASSOCIATION_RETAIN_NONATOMIC)
        previewVC.dataSource = dataSource
        previewVC.delegate = session
        previewVC.modalPresentationStyle = .overFullScreen
        ownWindow.present(controller: previewVC)
    }
}
