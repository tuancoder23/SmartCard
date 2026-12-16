package com.smartcard.equipment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smartcard.equipment.card.ApduResponse;
import com.smartcard.equipment.card.CardOperationException;
import com.smartcard.equipment.card.CardTransport;
import com.smartcard.equipment.database.DatabaseAccessException;
import java.util.concurrent.atomic.AtomicInteger;
import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;
import org.junit.jupiter.api.Test;

final class FirstPinChangeServiceTest {
    @Test void updatesDatabaseOnlyAfterAppletSuccess() throws Exception {
        AtomicInteger updates = new AtomicInteger();
        FirstPinChangeService.changeOnCard(success(), pin("123456"), pin("654321"),
                pin("654321"), updates::incrementAndGet);
        assertEquals(1, updates.get());
    }

    @Test void wrongOldPinDoesNotUpdateDatabase() {
        AtomicInteger updates = new AtomicInteger();
        assertThrows(CardOperationException.class, () -> FirstPinChangeService.changeOnCard(
                response(0x63C2), pin("111111"), pin("654321"), pin("654321"),
                updates::incrementAndGet));
        assertEquals(0, updates.get());
    }

    @Test void rejectsInvalidOrUnconfirmedNewPinBeforeApdu() {
        AtomicInteger transmissions = new AtomicInteger();
        CardTransport transport = (operation, command) -> {
            transmissions.incrementAndGet(); return ok();
        };
        assertThrows(DatabaseAccessException.class, () -> FirstPinChangeService.changeOnCard(
                transport, pin("123456"), pin("12A456"), pin("12A456"), () -> { }));
        assertThrows(DatabaseAccessException.class, () -> FirstPinChangeService.changeOnCard(
                transport, pin("123456"), pin("654321"), pin("654320"), () -> { }));
        assertEquals(0, transmissions.get());
    }

    @Test void disconnectDoesNotUpdateDatabase() {
        AtomicInteger updates = new AtomicInteger();
        CardTransport disconnected = (operation, command) -> {
            throw CardOperationException.transport("Mất kết nối", new Exception());
        };
        assertThrows(CardOperationException.class, () -> FirstPinChangeService.changeOnCard(
                disconnected, pin("123456"), pin("654321"), pin("654321"),
                updates::incrementAndGet));
        assertEquals(0, updates.get());
    }

    @Test void databaseFailureAfterAppletSuccessIsSurfacedForReconciliation() {
        assertThrows(DatabaseAccessException.class, () -> FirstPinChangeService.changeOnCard(
                success(), pin("123456"), pin("654321"), pin("654321"),
                () -> { throw new DatabaseAccessException("MySQL unavailable"); }));
    }

    private static CardTransport success() { return response(0x9000); }
    private static CardTransport response(int sw) {
        return (operation, command) -> ApduResponse.from(new ResponseAPDU(
                new byte[] {(byte) (sw >>> 8), (byte) sw}));
    }
    private static ApduResponse ok() {
        return ApduResponse.from(new ResponseAPDU(new byte[] {(byte) 0x90, 0x00}));
    }
    private static char[] pin(String value) { return value.toCharArray(); }
}
