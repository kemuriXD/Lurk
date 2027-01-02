#if DEBUG
    import UIKit

    /// How smoothly the app draws, as its main thread sees it. What the system draws later doesn't show.
    @MainActor
    final class FrameMeter: NSObject {
        private var link: CADisplayLink?
        private var last = 0.0
        private var lastWork = 0.0
        private var began = 0.0
        private var mainBefore = 0.0
        private var appBefore = 0.0
        private var step = 0.0
        private var late = 0
        private var hitch = 0.0
        private var longest = 0.0
        /// What the main thread worked in each frame, in seconds.
        private var work: [Double] = []

        func begin() {
            began = CACurrentMediaTime()
            mainBefore = Self.mainTime
            appBefore = Self.appTime
            lastWork = mainBefore
            let link = CADisplayLink(target: self, selector: #selector(tick))
            link.preferredFrameRateRange = CAFrameRateRange(minimum: 60, maximum: 120, preferred: 120)
            link.add(to: .main, forMode: .common)
            self.link = link
        }

        @objc private func tick(_ link: CADisplayLink) {
            let now = Self.mainTime
            if last > 0 {
                let gap = link.timestamp - last
                step = link.targetTimestamp - link.timestamp
                work.append(now - lastWork)
                if gap > step * 1.5 {
                    late += Int((gap / step).rounded()) - 1
                    hitch += gap - step
                    longest = max(longest, gap - step)
                }
            }
            last = link.timestamp
            lastWork = now
        }

        func end() -> String {
            link?.invalidate()
            link = nil
            let time = CACurrentMediaTime() - began
            let sorted = work.sorted()
            func part(_ share: Double) -> Double {
                sorted.isEmpty ? 0 : sorted[min(sorted.count - 1, Int(Double(sorted.count) * share))] * 1000
            }
            let numbers: [(String, Double)] = [
                ("seconds", time), ("hz", step > 0 ? 1 / step : 0), ("frames", Double(work.count)),
                ("late", Double(late)),
                ("hitch ms/s", hitch * 1000 / time), ("longest ms", longest * 1000), ("main p50 ms", part(0.5)),
                ("main p99 ms", part(0.99)), ("main max ms", part(1)),
                ("main %", (Self.mainTime - mainBefore) / time * 100),
                ("app %", (Self.appTime - appBefore) / time * 100), ("MB", Self.footprint),
            ]
            return numbers.map { "\($0.0) \(String(format: "%.1f", $0.1))" }.joined(separator: ", ")
        }

        private static var mainTime: Double {
            var time = timespec()
            clock_gettime(CLOCK_THREAD_CPUTIME_ID, &time)
            return Double(time.tv_sec) + Double(time.tv_nsec) / 1e9
        }

        private static var appTime: Double {
            var used = rusage()
            getrusage(RUSAGE_SELF, &used)
            let whole = used.ru_utime.tv_sec + used.ru_stime.tv_sec
            return Double(whole) + Double(used.ru_utime.tv_usec + used.ru_stime.tv_usec) / 1e6
        }

        /// What the system charges the app for. The video decoder runs in another process.
        static var footprint: Double {
            var info = task_vm_info_data_t()
            var count = mach_msg_type_number_t(MemoryLayout<task_vm_info_data_t>.size / MemoryLayout<natural_t>.size)
            let result = withUnsafeMutablePointer(to: &info) {
                $0.withMemoryRebound(to: integer_t.self, capacity: Int(count)) {
                    task_info(mach_task_self_, task_flavor_t(TASK_VM_INFO), $0, &count)
                }
            }
            return result == KERN_SUCCESS ? Double(info.phys_footprint) / 1_048_576 : -1
        }
    }
#endif
