/** Abstract parent of LostItem and FoundItem. Shared fields live here. */
public abstract class ItemReport {
    protected String itemID;
    protected String itemName;
    protected String category;
    protected String description;
    protected String location;
    protected String date;       // yyyy-MM-dd
    protected String userID;     // who submitted it
    protected String status;     // Pending, Matched or Resolved
    protected String imageFile;  // file name in data/uploads, or "-"
    protected long created;      // time submitted (milliseconds)

    public ItemReport(String itemID, String itemName, String category, String description,
                      String location, String date, String userID, String status,
                      String imageFile, long created) {
        this.itemID = itemID;
        this.itemName = itemName;
        this.category = category;
        this.description = description;
        this.location = location;
        this.date = date;
        this.userID = userID;
        this.status = status;
        this.imageFile = imageFile;
        this.created = created;
    }

    // ----- Polymorphic methods: LostItem and FoundItem override these -----
    public abstract String getType();          // "Lost" or "Found"
    public abstract String displayDetails();   // one-line summary

    public String getItemID() { return itemID; }
    public String getItemName() { return itemName; }
    public String getCategory() { return category; }
    public String getDescription() { return description; }
    public String getLocation() { return location; }
    public String getDate() { return date; }
    public String getUserID() { return userID; }
    public String getStatus() { return status; }
    public String getImageFile() { return imageFile; }
    public long getCreated() { return created; }

    public void setStatus(String status) { this.status = status; }
    public void setImageFile(String imageFile) { this.imageFile = imageFile; }

    public boolean hasImage() { return imageFile != null && !imageFile.equals("-"); }

    /** One line of lostItems.txt / foundItems.txt. */
    public String toFileString() {
        return itemID + "|" + itemName + "|" + category + "|" + description + "|" + location
                + "|" + date + "|" + userID + "|" + status + "|" + imageFile + "|" + created;
    }
}
