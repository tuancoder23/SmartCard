package com.smartcard.equipment.card;

import java.util.Arrays;
import javax.smartcardio.ResponseAPDU;

/** Immutable APDU response data and status mapping for the UI. */
public final class ApduResponse {

    public static final int SW_SUCCESS = 0x9000;

    private final byte[] data;
    private final int statusWord;

    private ApduResponse(byte[] data, int statusWord) {
        this.data = Arrays.copyOf(data, data.length);
        this.statusWord = statusWord;
    }

    public static ApduResponse from(ResponseAPDU response) {
        return new ApduResponse(response.getData(), response.getSW());
    }

    public byte[] getData() {
        return Arrays.copyOf(data, data.length);
    }

    public int getStatusWord() {
        return statusWord;
    }

    public boolean isSuccess() {
        return statusWord == SW_SUCCESS;
    }

    public ApduResponse requireSuccess(String operation) throws CardOperationException {
        if (!isSuccess()) {
            throw CardOperationException.status(operation, statusWord);
        }
        return this;
    }

    public static String describeStatus(int statusWord) {
        if ((statusWord & 0xFFF0) == 0x63C0) {
            return "PIN sai, còn " + (statusWord & 0x000F) + " lần thử";
        }
        switch (statusWord) {
            case 0x9000:
                return "Thành công";
            case 0x6982:
                return "Chưa xác thực PIN hoặc chưa đủ quyền";
            case 0x6983:
                return "PIN đã bị khóa";
            case 0x6988:
                return "Kiểm tra toàn vẹn dữ liệu thất bại";
            case 0x6700:
                return "Độ dài APDU không hợp lệ";
            case 0x6A80:
                return "Dữ liệu không hợp lệ";
            case 0x6A82:
                return "Không tìm thấy applet; hãy nạp CAP và cài đúng AID trên thẻ/simulator";
            case 0x6A86:
                return "P1/P2 không hợp lệ";
            case 0x6A88:
                return "Không tìm thấy dữ liệu tham chiếu, hồ sơ hoặc RSA key";
            case 0x6D00:
                return "Lệnh không được hỗ trợ";
            case 0x6E00:
                return "CLA không được hỗ trợ";
            case 0x6F00:
                return "Lỗi nội bộ trên thẻ";
            default:
                return "Thẻ trả trạng thái không xác định";
        }
    }
}
