/** A report from a student who lost something. */
public class LostItem extends ItemReport {
    public LostItem(String itemID, String itemName, String category, String description,
                    String location, String date, String userID, String status,
                    String imageFile, long created) {
        super(itemID, itemName, category, description, location, date, userID,
                status, imageFile, created);
    }

    @Override
    public String getType() { return "Lost"; }

    @Override
    public String displayDetails() {
        return "LOST " + itemID + ": " + itemName + " (last seen at " + location + " on " + date + ")";
    }
}
