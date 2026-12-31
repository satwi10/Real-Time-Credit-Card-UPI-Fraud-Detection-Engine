package com.project087.fraud.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "transactions")
public class TransactionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "txn_id", nullable = false, unique = true, length = 64)
    private String txnId;

    @Column(name = "submitted_by_user_id")
    private Long submittedByUserId;

    @Column(nullable = false, length = 16)
    private String channel;

    @Column(name = "sender_id", nullable = false, length = 64)
    private String senderId;

    @Column(name = "receiver_id", nullable = false, length = 128)
    private String receiverId;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "merchant_category", nullable = false, length = 64)
    private String merchantCategory;

    @Column(name = "hour_of_day", nullable = false)
    private int hourOfDay;

    @Column(name = "is_night", nullable = false)
    private int isNight;

    @Column(name = "txn_velocity_1h", nullable = false)
    private int txnVelocity1h;

    @Column(name = "small_txn_count_10m", nullable = false)
    private int smallTxnCount10m;

    @Column(name = "avg_amount_30d", nullable = false, precision = 15, scale = 2)
    private BigDecimal avgAmount30d = BigDecimal.ZERO;

    @Column(name = "is_new_payee", nullable = false)
    private int isNewPayee;

    @Column(name = "is_new_device", nullable = false)
    private int isNewDevice;

    @Column(name = "is_remote_app", nullable = false)
    private int isRemoteApp;

    @Column(name = "is_prepaid_card", nullable = false)
    private int isPrepaidCard;

    @Column(name = "location_mismatch", nullable = false)
    private int locationMismatch;

    @Column(name = "shared_ip_flag", nullable = false)
    private int sharedIpFlag;

    @Column(name = "old_balance", precision = 15, scale = 2)
    private BigDecimal oldBalance;

    @Column(name = "new_balance", precision = 15, scale = 2)
    private BigDecimal newBalance;

    @Column(name = "recent_inbound_credit", nullable = false)
    private int recentInboundCredit;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public String getTxnId() { return txnId; }
    public void setTxnId(String txnId) { this.txnId = txnId; }
    public Long getSubmittedByUserId() { return submittedByUserId; }
    public void setSubmittedByUserId(Long submittedByUserId) { this.submittedByUserId = submittedByUserId; }
    public String getChannel() { return channel; }
    public void setChannel(String channel) { this.channel = channel; }
    public String getSenderId() { return senderId; }
    public void setSenderId(String senderId) { this.senderId = senderId; }
    public String getReceiverId() { return receiverId; }
    public void setReceiverId(String receiverId) { this.receiverId = receiverId; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getMerchantCategory() { return merchantCategory; }
    public void setMerchantCategory(String merchantCategory) { this.merchantCategory = merchantCategory; }
    public int getHourOfDay() { return hourOfDay; }
    public void setHourOfDay(int hourOfDay) { this.hourOfDay = hourOfDay; }
    public int getIsNight() { return isNight; }
    public void setIsNight(int isNight) { this.isNight = isNight; }
    public int getTxnVelocity1h() { return txnVelocity1h; }
    public void setTxnVelocity1h(int txnVelocity1h) { this.txnVelocity1h = txnVelocity1h; }
    public int getSmallTxnCount10m() { return smallTxnCount10m; }
    public void setSmallTxnCount10m(int smallTxnCount10m) { this.smallTxnCount10m = smallTxnCount10m; }
    public BigDecimal getAvgAmount30d() { return avgAmount30d; }
    public void setAvgAmount30d(BigDecimal avgAmount30d) { this.avgAmount30d = avgAmount30d; }
    public int getIsNewPayee() { return isNewPayee; }
    public void setIsNewPayee(int isNewPayee) { this.isNewPayee = isNewPayee; }
    public int getIsNewDevice() { return isNewDevice; }
    public void setIsNewDevice(int isNewDevice) { this.isNewDevice = isNewDevice; }
    public int getIsRemoteApp() { return isRemoteApp; }
    public void setIsRemoteApp(int isRemoteApp) { this.isRemoteApp = isRemoteApp; }
    public int getIsPrepaidCard() { return isPrepaidCard; }
    public void setIsPrepaidCard(int isPrepaidCard) { this.isPrepaidCard = isPrepaidCard; }
    public int getLocationMismatch() { return locationMismatch; }
    public void setLocationMismatch(int locationMismatch) { this.locationMismatch = locationMismatch; }
    public int getSharedIpFlag() { return sharedIpFlag; }
    public void setSharedIpFlag(int sharedIpFlag) { this.sharedIpFlag = sharedIpFlag; }
    public BigDecimal getOldBalance() { return oldBalance; }
    public void setOldBalance(BigDecimal oldBalance) { this.oldBalance = oldBalance; }
    public BigDecimal getNewBalance() { return newBalance; }
    public void setNewBalance(BigDecimal newBalance) { this.newBalance = newBalance; }
    public int getRecentInboundCredit() { return recentInboundCredit; }
    public void setRecentInboundCredit(int recentInboundCredit) { this.recentInboundCredit = recentInboundCredit; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
