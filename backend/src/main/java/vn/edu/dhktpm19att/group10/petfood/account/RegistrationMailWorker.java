package vn.edu.dhktpm19att.group10.petfood.account;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Sends queued emails one at a time, with up to three attempts and an exponential back-off (BR19). */
@Component
@EnableScheduling
class RegistrationMailWorker {
    private final NotificationRepository outbox;
    private final TransactionTemplate transactions;
    private final JavaMailSender mail;
    private final String from;

    RegistrationMailWorker(NotificationRepository outbox, TransactionTemplate transactions, JavaMailSender mail,
            @Value("${app.mail.from}") String from) {
        this.outbox = outbox;
        this.transactions = transactions;
        this.mail = mail;
        this.from = from;
    }

    @Scheduled(fixedDelay = 5000)
    void sendDueMail() {
        transactions.executeWithoutResult(transaction -> outbox.lockNextDue().ifPresent(this::deliver));
    }

    private void deliver(NotificationRepository.Due event) {
        if (event.email() == null) {
            outbox.markCancelled(event.id());
            return;
        }
        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(event.email());
        message.setSubject("PetFood | Đăng ký thành công");
        message.setText("Tài khoản PetFood của bạn đã được tạo. Bạn có thể đăng nhập bằng email đã đăng ký.");
        if (event.orderCode() != null) {
            message.setSubject("PetFood | Xác nhận đơn hàng COD");
            message.setText("PetFood đã nhận đơn " + event.orderCode() + ". Bạn sẽ thanh toán khi nhận hàng.");
        }
        try {
            mail.send(message);
        } catch (MailException exception) {
            int attempts = event.attempts() + 1;
            outbox.markAttemptFailed(event.id(), attempts, attempts >= 3 ? "FAILED" : "PENDING",
                    30 * (1 << (attempts - 1)));
            return;
        }
        outbox.markSent(event.id());
    }
}
