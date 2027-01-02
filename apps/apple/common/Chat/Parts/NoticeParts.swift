import SwiftUI

extension ChatNoticeModel.Kind {
    var icon: IconName {
        switch self {
        case .pin: .pin
        case .poll, .prediction: .poll
        case .train: .train
        }
    }
}

extension ChatNoticeModel {
    var icon: IconName { kind.icon }

    /// Of a poll the leading bar stands out, as the two of a prediction do.
    fileprivate func colour(_ index: Int) -> UInt32 {
        switch kind {
        case .prediction: [0xFF4F_A8FF, 0xFFFF_7AA8, 0xFF5F_D38D, 0xFFF5_C451][index % 4]
        case .train: 0xFFA9_70FF
        default: isLeading(index) ? 0xFF4F_D1DE : 0xFFA0_A6B0
        }
    }

    private func isLeading(_ index: Int) -> Bool {
        let most = answers.compactMap(\.percent).max() ?? 0
        return most > 0 && answers[index].percent == most
    }
}

/// "Poll, 1:12 left". It counts by itself.
struct NoticeTitle: View {
    let notice: ChatNoticeModel
    @Environment(\.holdsStill) private var holdsStill

    /// Where the seconds are counted from has to lie in the past.
    private static let aDay: TimeInterval = 86400

    var body: some View {
        if let end = notice.endsAt {
            if holdsStill {
                text(end, RunningTime.stillAt)
            } else {
                TimelineView(.periodic(from: end - Self.aDay, by: 1)) { text(end, $0.date) }
            }
        } else {
            Text(notice.title)
        }
    }

    private func text(_ end: Date, _ now: Date) -> some View {
        let left = Int(end.timeIntervalSince(now).rounded(.up))
        let time = String(format: "%d:%02d", left / 60, left % 60)
        return Text(left > 0 ? "\(notice.title), \(time) left" : notice.title).monospacedDigit()
    }
}

/// What can be voted for, one bar under the other.
struct AnswerBars: View {
    let notice: ChatNoticeModel

    var body: some View {
        VStack(spacing: CGFloat(8).inChat) {
            ForEach(Array(notice.answers.enumerated()), id: \.element.id) { index, answer in
                AnswerBar(answer: answer, colour: notice.colour(index))
            }
        }
    }
}

/// Something to vote for, with a bar as long as its share.
private struct AnswerBar: View {
    let answer: ChatNoticeModel.Answer
    let colour: UInt32
    @Environment(\.colors) private var colors
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        HStack(spacing: CGFloat(8).inChat) {
            Text(answer.title).textStyle(ChatText.answer).lineLimit(2)
                .frame(maxWidth: .infinity, alignment: .leading)
            if answer.won { Icon(name: .check, side: CGFloat(18).inChat).accessibilityLabel("Won") }
            if let percent = answer.percent {
                Text("\(percent)%").textStyle(Tokens.Text.Phone.button).monospacedDigit().fixedSize()
            }
        }
        .foregroundStyle(colors.text)
        .padding(.horizontal, CGFloat(12).inChat)
        .padding(.vertical, CGFloat(6).inChat)
        .frame(minHeight: CGFloat(40).inChat)
        .background(alignment: .leading) {
            GeometryReader { room in
                Color(cgColor: ChatColours.colour(colour)).opacity(0.35)
                    .frame(width: room.size.width * CGFloat(min(100, max(0, answer.percent ?? 0))) / 100)
            }
        }
        .background((scheme == .light ? Color.black : .white).opacity(0.08))
        .clipShape(RoundedRectangle(cornerRadius: CGFloat(10).inChat))
        .accessibilityElement(children: .combine)
    }
}
