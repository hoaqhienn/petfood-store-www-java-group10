package vn.edu.dhktpm19att.group10.petfood.tracking;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Raw events and impressions are kept 90 days (BR26). Orders are business records and are never touched. */
@Component
class TrackingRetention {
    private final TrackingRepository tracking;

    TrackingRetention(TrackingRepository tracking) {
        this.tracking = tracking;
    }

    @Scheduled(cron = "${app.tracking.retention-cron:0 30 3 * * *}", zone = "Asia/Ho_Chi_Minh")
    int purge() {
        return tracking.purgeOlderThan90Days();
    }
}
