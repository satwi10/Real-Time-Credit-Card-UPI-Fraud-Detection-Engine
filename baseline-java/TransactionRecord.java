public class TransactionRecord {
    public String txnId;
    public String channel;            // "CARD" or "UPI"
    public double amount;
    public String merchantCategory;
    public int hourOfDay;
    public int isNight;               // 1 if 12 AM - 5:59 AM
    public int txnVelocity1h;
    public int smallTxnCount10m;
    public double avgAmount30d;       // 0 if brand-new user (cold start)
    public int isNewPayee;
    public int isNewDevice;
    public int isRemoteApp;
    public int isPrepaidCard;
    public int locationMismatch;
    public int sharedIpFlag;
    public double oldBalance;         // 0 if empty (CARD)
    public int recentInboundCredit;
    public int isFraud;               // ground truth label (for testing only)
    public String scenarioTag;        // scenario name (for testing only)
}