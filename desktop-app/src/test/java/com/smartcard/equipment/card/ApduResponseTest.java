package com.smartcard.equipment.card;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import javax.smartcardio.ResponseAPDU;
import org.junit.jupiter.api.Test;

class ApduResponseTest {

    @Test
    void mapsPinRetryStatus() {
        ApduResponse response = ApduResponse.from(
                new ResponseAPDU(new byte[] {(byte) 0x63, (byte) 0xC2}));

        CardOperationException failure = assertThrows(
                CardOperationException.class,
                () -> response.requireSuccess("Xác thực PIN"));

        assertEquals(0x63C2, failure.getStatusWord());
        assertEquals("PIN sai, còn 2 lần thử", ApduResponse.describeStatus(0x63C2));
    }

    @Test
    void recognizesSuccess() throws CardOperationException {
        ApduResponse response = ApduResponse.from(
                new ResponseAPDU(new byte[] {(byte) 0x90, 0x00}));
        assertEquals(response, response.requireSuccess("Test"));
    }

    @Test
    void explainsAppletNotFoundStatus() {
        assertEquals(
                "Không tìm thấy applet; hãy nạp CAP và cài đúng AID trên thẻ/simulator",
                ApduResponse.describeStatus(0x6A82));
    }
}
