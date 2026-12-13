package com.smartcard.equipment.card;

import javax.smartcardio.CommandAPDU;

/** Minimal transport boundary used by card application services and tests. */
public interface CardTransport {

    ApduResponse transmit(String operation, CommandAPDU command)
            throws CardOperationException;
}
