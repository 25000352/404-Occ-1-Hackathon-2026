/** A report from a student who found something. */
public class FoundItem extends ItemReport {
    public FoundItem(String itemID, String itemName, String category, String description,
                     String location, String date, String userID, String status,
                     String imageFile, long created) {
        super(itemID, itemName, category, description, location, date, userID,
                status, imageFile, created);
    }

    @Override
    public String getType() { return "Found"; }

    @Override
    public String displayDetails() {
        return "FOUND " + itemID + ": " + itemName + " (found at " + location + " on " + date + ")";
    }
}
