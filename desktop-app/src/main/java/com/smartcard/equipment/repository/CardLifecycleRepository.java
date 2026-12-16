package com.smartcard.equipment.repository;

import com.smartcard.equipment.card.CardService;
import com.smartcard.equipment.database.ConnectionFactory;
import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.SmartCardRecord;
import com.smartcard.equipment.security.RsaCardIdentity;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

/** Transactional persistence for issuance, PIN policy and card lifecycle. */
public final class CardLifecycleRepository {
    private static final String SELECT = "SELECT c.id, c.card_uid, c.student_id, "
            + "s.student_code, s.full_name, c.status, c.must_change_pin, "
            + "k.public_key_fingerprint, c.issued_at, c.activated_at, c.revoked_at, "
            + "c.replaced_card_id FROM cards c LEFT JOIN students s ON s.id=c.student_id "
            + "LEFT JOIN trusted_card_keys k ON k.card_id=c.card_uid ";
    private final ConnectionFactory connections;

    public CardLifecycleRepository() { this(ConnectionFactory.runtime()); }
    public CardLifecycleRepository(ConnectionFactory connections) { this.connections = connections; }

    public List<SmartCardRecord> findAll() throws DatabaseAccessException {
        return query(SELECT + "ORDER BY c.issued_at DESC", null);
    }

    public List<SmartCardRecord> findByStudentId(long studentId) throws DatabaseAccessException {
        return query(SELECT + "WHERE c.student_id=? ORDER BY c.issued_at DESC", studentId);
    }

    public SmartCardRecord findByCardId(byte[] cardId) throws DatabaseAccessException {
        try (Connection connection = connections.open();
                PreparedStatement statement = connection.prepareStatement(SELECT + "WHERE c.card_uid=?")) {
            statement.setBytes(1, cardId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new DatabaseAccessException("Smart Card chưa được đăng ký.");
                return read(result);
            }
        } catch (SQLException exception) {
            throw new DatabaseAccessException("Không thể đọc vòng đời Smart Card.", exception);
        }
    }

    public void beginIssuance(long studentId, RsaCardIdentity identity, long actorId,
            Long replacedCardId) throws DatabaseAccessException {
        inTransaction(connection -> {
            requireActiveStudent(connection, studentId);
            if (exists(connection, "SELECT 1 FROM cards WHERE card_uid=?", identity.getCardId()))
                throw new DatabaseAccessException("Card ID đã được đăng ký trước đó.");
            if (exists(connection, "SELECT 1 FROM trusted_card_keys WHERE public_key_fingerprint=?",
                    identity.getFingerprint()))
                throw new DatabaseAccessException("RSA public key đã được đăng ký trước đó.");
            if (pendingCardExists(connection, studentId))
                throw new DatabaseAccessException(
                        "Sinh viên đã có lần phát hành PENDING; hãy đối soát trước.");
            if (replacedCardId == null && currentCardExists(connection, studentId))
                throw new DatabaseAccessException("Sinh viên đã có thẻ hiện hành; hãy dùng chức năng thay thế.");
            if (replacedCardId != null) requireReplacement(connection, replacedCardId, studentId);
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO cards(card_uid,student_id,status,must_change_pin,replaced_card_id,issued_by_user_id) "
                            + "VALUES (?,?,'PENDING',TRUE,?,?)")) {
                statement.setBytes(1, identity.getCardId()); statement.setLong(2, studentId);
                if (replacedCardId == null) statement.setNull(3, Types.BIGINT);
                else statement.setLong(3, replacedCardId);
                statement.setLong(4, actorId); statement.executeUpdate();
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO trusted_card_keys(card_id,key_version,rsa_modulus,rsa_exponent,public_key_fingerprint,key_status) "
                            + "VALUES (?,1,?,?,?,'PENDING')")) {
                statement.setBytes(1, identity.getCardId()); statement.setBytes(2, identity.getModulus());
                statement.setBytes(3, identity.getExponent()); statement.setBytes(4, identity.getFingerprint());
                statement.executeUpdate();
            }
        });
    }

    public void activate(byte[] cardId) throws DatabaseAccessException {
        inTransaction(connection -> {
            Pending pending = lockPending(connection, cardId);
            if (pending.replacedCardId != null) revoke(connection, pending.replacedCardId);
            updateOne(connection, "UPDATE trusted_card_keys SET key_status='ACTIVE' WHERE card_id=? AND key_status='PENDING'", cardId);
            updateOne(connection, "UPDATE cards SET status='ACTIVE',activated_at=CURRENT_TIMESTAMP(6) WHERE card_uid=? AND status='PENDING'", cardId);
        });
    }

    public void markFailed(byte[] cardId, String failureCode) throws DatabaseAccessException {
        inTransaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE trusted_card_keys SET key_status='FAILED' WHERE card_id=? AND key_status='PENDING'")) {
                statement.setBytes(1, cardId); statement.executeUpdate();
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE cards SET status='FAILED',failed_at=CURRENT_TIMESTAMP(6),failure_code=? "
                            + "WHERE card_uid=? AND status='PENDING'")) {
                statement.setString(1, limit(failureCode,64)); statement.setBytes(2, cardId); statement.executeUpdate();
            }
        });
    }

    public void block(long cardRowId) throws DatabaseAccessException {
        updateStatus(cardRowId, "ACTIVE", "BLOCKED", false);
    }

    public void revoke(long cardRowId) throws DatabaseAccessException {
        inTransaction(connection -> revoke(connection, cardRowId));
    }

    public boolean mustChangePin(byte[] cardId, long studentId) throws DatabaseAccessException {
        try (Connection connection = connections.open(); PreparedStatement statement = connection.prepareStatement(
                "SELECT must_change_pin FROM cards WHERE card_uid=? AND student_id=? AND status='ACTIVE'")) {
            statement.setBytes(1, cardId); statement.setLong(2, studentId);
            try (ResultSet result=statement.executeQuery()) {
                if(!result.next()) throw new DatabaseAccessException("Thẻ không ACTIVE hoặc không thuộc sinh viên đang đăng nhập.");
                return result.getBoolean(1);
            }
        } catch(SQLException e){ throw new DatabaseAccessException("Không thể kiểm tra chính sách PIN.",e); }
    }

    public void markPinChanged(byte[] cardId, long studentId) throws DatabaseAccessException {
        try (Connection connection=connections.open(); PreparedStatement statement=connection.prepareStatement(
                "UPDATE cards SET must_change_pin=FALSE WHERE card_uid=? AND student_id=? AND status='ACTIVE' AND must_change_pin=TRUE")) {
            statement.setBytes(1,cardId); statement.setLong(2,studentId);
            if(statement.executeUpdate()!=1) throw new DatabaseAccessException("Không thể hoàn tất trạng thái đổi PIN; cần đối soát.");
        } catch(SQLException e){ throw new DatabaseAccessException("Applet đã đổi PIN nhưng MySQL chưa cập nhật; hãy dùng chức năng đối soát PIN.",e); }
    }

    private List<SmartCardRecord> query(String sql, Long studentId) throws DatabaseAccessException {
        try(Connection c=connections.open();PreparedStatement s=c.prepareStatement(sql)){
            if(studentId!=null)s.setLong(1,studentId); try(ResultSet r=s.executeQuery()){
                List<SmartCardRecord> values=new ArrayList<>(); while(r.next())values.add(read(r)); return values;}
        }catch(SQLException e){throw new DatabaseAccessException("Không thể đọc danh sách Smart Card.",e);}
    }
    private static SmartCardRecord read(ResultSet r)throws SQLException{
        byte[] fp=r.getBytes("public_key_fingerprint");
        long sidValue=r.getLong("student_id"); Long sid=r.wasNull()?null:sidValue;
        long replacedValue=r.getLong("replaced_card_id"); Long replaced=r.wasNull()?null:replacedValue;
        return new SmartCardRecord(r.getLong("id"),CardService.toHex(r.getBytes("card_uid")),sid,
                r.getString("student_code"),r.getString("full_name"),r.getString("status"),r.getBoolean("must_change_pin"),
                fp==null?null:CardService.toHex(fp),time(r,"issued_at"),time(r,"activated_at"),time(r,"revoked_at"),
                replaced);
    }
    private static java.time.LocalDateTime time(ResultSet r,String name)throws SQLException{var t=r.getTimestamp(name);return t==null?null:t.toLocalDateTime();}
    private void updateStatus(long id,String from,String to,boolean rev)throws DatabaseAccessException{
        try(Connection c=connections.open();PreparedStatement s=c.prepareStatement("UPDATE cards SET status=?,revoked_at="+(rev?"CURRENT_TIMESTAMP(6)":"NULL")+" WHERE id=? AND status=?")){
            s.setString(1,to);s.setLong(2,id);s.setString(3,from);if(s.executeUpdate()!=1)throw new DatabaseAccessException("Trạng thái thẻ đã thay đổi; hãy tải lại.");
        }catch(SQLException e){throw new DatabaseAccessException("Không thể cập nhật trạng thái thẻ.",e);}
    }
    private static void revoke(Connection c,long id)throws Exception{
        byte[] uid;try(PreparedStatement s=c.prepareStatement("SELECT card_uid FROM cards WHERE id=? AND status IN ('ACTIVE','BLOCKED') FOR UPDATE")){s.setLong(1,id);try(ResultSet r=s.executeQuery()){if(!r.next())throw new DatabaseAccessException("Chỉ thu hồi được thẻ ACTIVE/BLOCKED.");uid=r.getBytes(1);}}
        updateOne(c,"UPDATE trusted_card_keys SET key_status='REVOKED',revoked_at=CURRENT_TIMESTAMP(6) WHERE card_id=? AND key_status='ACTIVE'",uid);
        try(PreparedStatement s=c.prepareStatement("UPDATE cards SET status='REVOKED',revoked_at=CURRENT_TIMESTAMP(6),must_change_pin=FALSE WHERE id=?")){s.setLong(1,id);s.executeUpdate();}
    }
    private static Pending lockPending(Connection c,byte[] uid)throws Exception{try(PreparedStatement s=c.prepareStatement("SELECT replaced_card_id FROM cards WHERE card_uid=? AND status='PENDING' FOR UPDATE")){s.setBytes(1,uid);try(ResultSet r=s.executeQuery()){if(!r.next())throw new DatabaseAccessException("Không tìm thấy lần phát hành PENDING.");long id=r.getLong(1);return new Pending(r.wasNull()?null:id);}}}
    private static void requireActiveStudent(Connection c,long id)throws Exception{try(PreparedStatement s=c.prepareStatement("SELECT 1 FROM students WHERE id=? AND status='ACTIVE' FOR UPDATE")){s.setLong(1,id);try(ResultSet r=s.executeQuery()){if(!r.next())throw new DatabaseAccessException("Sinh viên không tồn tại hoặc không ACTIVE.");}}}
    private static boolean currentCardExists(Connection c,long sid)throws SQLException{try(PreparedStatement s=c.prepareStatement("SELECT 1 FROM cards WHERE student_id=? AND status IN ('ACTIVE','BLOCKED') FOR UPDATE")){s.setLong(1,sid);try(ResultSet r=s.executeQuery()){return r.next();}}}
    private static boolean pendingCardExists(Connection c,long sid)throws SQLException{try(PreparedStatement s=c.prepareStatement("SELECT 1 FROM cards WHERE student_id=? AND status='PENDING' FOR UPDATE")){s.setLong(1,sid);try(ResultSet r=s.executeQuery()){return r.next();}}}
    private static void requireReplacement(Connection c,long id,long sid)throws Exception{try(PreparedStatement s=c.prepareStatement("SELECT 1 FROM cards WHERE id=? AND student_id=? AND status IN ('ACTIVE','BLOCKED') FOR UPDATE")){s.setLong(1,id);s.setLong(2,sid);try(ResultSet r=s.executeQuery()){if(!r.next())throw new DatabaseAccessException("Thẻ được thay thế không còn là thẻ hiện hành của sinh viên.");}}}
    private static boolean exists(Connection c,String sql,byte[] value)throws SQLException{try(PreparedStatement s=c.prepareStatement(sql)){s.setBytes(1,value);try(ResultSet r=s.executeQuery()){return r.next();}}}
    private static void updateOne(Connection c,String sql,byte[] uid)throws Exception{try(PreparedStatement s=c.prepareStatement(sql)){s.setBytes(1,uid);if(s.executeUpdate()!=1)throw new DatabaseAccessException("Dữ liệu vòng đời thẻ không còn ở trạng thái mong đợi.");}}
    private void inTransaction(SqlWork work)throws DatabaseAccessException{Connection c=null;try{c=connections.open();c.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);c.setAutoCommit(false);work.run(c);c.commit();}catch(DatabaseAccessException e){rollback(c);throw e;}catch(Exception e){rollback(c);throw new DatabaseAccessException("Không thể cập nhật vòng đời Smart Card.",e);}finally{close(c);}}
    private static void rollback(Connection c){if(c!=null)try{c.rollback();}catch(SQLException ignored){}}
    private static void close(Connection c){if(c!=null)try{c.close();}catch(SQLException ignored){}}
    private static String limit(String s,int n){return s==null?null:s.substring(0,Math.min(n,s.length()));}
    @FunctionalInterface private interface SqlWork{void run(Connection c)throws Exception;}
    private record Pending(Long replacedCardId){}
}
