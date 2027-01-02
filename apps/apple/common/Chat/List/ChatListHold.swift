#if os(iOS)
    import UIKit

    /// The system's menu for a row that is held. The row can't slide away from under the finger: a list that is touched
    /// keeps what comes back, and so does one with a menu over it.
    extension ChatListView {
        @objc(collectionView:contextMenuConfigurationForItemsAtIndexPaths:point:)
        func collectionView(
            _: UICollectionView, contextMenuConfigurationForItemsAt paths: [IndexPath], point _: CGPoint
        ) -> UIContextMenuConfiguration? {
            guard let index = paths.first?.item, rows.indices.contains(index), let menu = menu(rows[index].model) else {
                return nil
            }
            isHeld = true
            letGoUnlessOpen()
            return UIContextMenuConfiguration(identifier: index as NSNumber, previewProvider: nil) { _ in menu }
        }

        /// The finger can leave before the menu is there, and nobody says so.
        private func letGoUnlessOpen() {
            DispatchQueue.main.asyncAfter(deadline: .now() + 1) { [weak self] in
                guard let self, !hasMenu else { return }
                isHeld = false
            }
        }

        @objc(collectionView:willDisplayContextMenuWithConfiguration:animator:)
        func collectionView(
            _: UICollectionView, willDisplayContextMenu _: UIContextMenuConfiguration,
            animator _: (any UIContextMenuInteractionAnimating)?
        ) {
            hasMenu = true
            isHeld = true
        }

        @objc(collectionView:willEndContextMenuInteractionWithConfiguration:animator:)
        func collectionView(
            _: UICollectionView, willEndContextMenuInteraction _: UIContextMenuConfiguration,
            animator: (any UIContextMenuInteractionAnimating)?
        ) {
            hasMenu = false
            let end = { [weak self] in
                guard let self, !hasMenu else { return }
                isHeld = false
            }
            if let animator { animator.addCompletion(end) } else { end() }
        }

        @objc(collectionView:contextMenuConfiguration:highlightPreviewForItemAtIndexPath:)
        func collectionView(
            _: UICollectionView, contextMenuConfiguration _: UIContextMenuConfiguration,
            highlightPreviewForItemAt path: IndexPath
        ) -> UITargetedPreview? { lifted(path) }

        @objc(collectionView:contextMenuConfiguration:dismissalPreviewForItemAtIndexPath:)
        func collectionView(
            _: UICollectionView, contextMenuConfiguration _: UIContextMenuConfiguration,
            dismissalPreviewForItemAt path: IndexPath
        ) -> UITargetedPreview? { lifted(path) }

        /// A message gets a ground of its own. A card has one.
        private func lifted(_ path: IndexPath) -> UITargetedPreview? {
            guard let cell = list.cellForItem(at: path) as? ChatCell, let row = cell.row else { return nil }
            let look = UIPreviewParameters()
            let isCard = row.card != nil
            let room = isCard ? CGSize.zero : CGSize(width: 12, height: 13)
            let place = (row.card ?? CGRect(x: 0, y: 0, width: row.tools.width, height: row.height))
                .offsetBy(dx: margin, dy: 0).insetBy(dx: -room.width, dy: -room.height)
            look.visiblePath = UIBezierPath(roundedRect: place, cornerRadius: isCard ? 12 : 16)
            let colours = row.tools.look.isLight ? Tokens.light : Tokens.dark
            look.backgroundColor = UIColor(isCard ? colours.background : colours.surfaceHigh)
            return UITargetedPreview(view: cell, parameters: look)
        }
    }
#endif
