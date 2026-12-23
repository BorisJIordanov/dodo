package com.dodo.payment;

import com.dodo.session.ParkingSession;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Every payment ever attempted. The database refuses to charge a session twice. */
public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    @Query("""
            select p from Payment p
            where p.session = :session and p.kind = PaymentKind.CHARGE and p.status = :status
            """)
    Optional<Payment> findCharge(ParkingSession session, PaymentStatus status);

    List<Payment> findAllByOrderByCreatedAt();
}
