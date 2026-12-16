package com.smartcard.equipment.database;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.smartcard.equipment.model.Student;
import com.smartcard.equipment.model.UserAccount;
import com.smartcard.equipment.repository.CardLifecycleRepository;
import com.smartcard.equipment.repository.StudentRepository;
import com.smartcard.equipment.repository.UserRepository;
import com.smartcard.equipment.security.RsaCardIdentity;
import com.smartcard.equipment.service.PasswordHasher;
import com.smartcard.equipment.service.StudentManagementService;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.LocalDate;
import java.util.Arrays;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Destructive only on the explicitly named smartcard_test schema. */
class Task09CardLifecycleIT {
    private static ConnectionFactory connections;

    @BeforeAll static void prepare() {
        String url=System.getenv("SMARTCARD_TEST_DB_URL");
        String user=System.getenv("SMARTCARD_TEST_DB_USER");
        String password=System.getenv("SMARTCARD_TEST_DB_PASSWORD");
        assumeTrue(url!=null&&user!=null&&password!=null,"Cần SMARTCARD_TEST_DB_*.");
        assumeTrue(url.matches(".*/smartcard_test(?:\\?.*)?$"),
                "Task 09 IT chỉ được clean schema smartcard_test.");
        Flyway flyway=Flyway.configure().dataSource(url,user,password)
                .locations("filesystem:../database/migrations").cleanDisabled(false).load();
        flyway.clean(); flyway.migrate();
        connections=()->java.sql.DriverManager.getConnection(url,user,password);
    }

    @Test void issuePinGateBlockAndReplacementPreserveHistory() throws Exception {
        Student student=new StudentManagementService(new StudentRepository(connections)).create(
                new Student(null,"SV90909","Task 09 Student",LocalDate.of(2000,1,1),"T09","ACTIVE"));
        UserAccount admin=new UserRepository(connections).create(
                new UserAccount(null,"admin.t09","Admin T09","ADMIN","ACTIVE"),
                new PasswordHasher().hash("Task 09 Admin Password".toCharArray()));
        CardLifecycleRepository cards=new CardLifecycleRepository(connections);
        RsaCardIdentity first=identity();
        cards.beginIssuance(student.id(),first,admin.id(),null);
        assertEquals("PENDING",cards.findByCardId(first.getCardId()).status());
        cards.activate(first.getCardId());
        assertTrue(cards.mustChangePin(first.getCardId(),student.id()));
        cards.markPinChanged(first.getCardId(),student.id());
        assertFalse(cards.mustChangePin(first.getCardId(),student.id()));
        var old=cards.findByCardId(first.getCardId());
        cards.block(old.id());

        RsaCardIdentity replacement=identity();
        cards.beginIssuance(student.id(),replacement,admin.id(),old.id());
        cards.activate(replacement.getCardId());
        assertEquals("REVOKED",cards.findByCardId(first.getCardId()).status());
        assertEquals("ACTIVE",cards.findByCardId(replacement.getCardId()).status());
        assertEquals(2,cards.findByStudentId(student.id()).size());
    }

    private static RsaCardIdentity identity() throws Exception {
        var generator=KeyPairGenerator.getInstance("RSA"); generator.initialize(2048);
        RSAPublicKey key=(RSAPublicKey)generator.generateKeyPair().getPublic();
        byte[] modulus=fixed(key.getModulus().toByteArray(),256);
        byte[] exponent=fixed(key.getPublicExponent().toByteArray(),3);
        byte[] cardId=java.security.SecureRandom.getInstanceStrong().generateSeed(8);
        return RsaCardIdentity.create(new byte[]{1,1,1,8,0,3},cardId,modulus,exponent);
    }

    private static byte[] fixed(byte[] value,int length) {
        if(value.length==length)return value;
        if(value.length==length+1&&value[0]==0)return Arrays.copyOfRange(value,1,value.length);
        byte[] result=new byte[length];System.arraycopy(value,0,result,length-value.length,value.length);return result;
    }
}
