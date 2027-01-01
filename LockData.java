import java.util.ArrayList;
import java.util.List;

class LockData{
	String owner;
	
		List<String> allowedlist = new ArrayList<String>();
	
	public LockData(String owner) {
		
		this.owner=owner;
	}
	
	boolean allowed(String name) {
		if(name.equalsIgnoreCase(owner)) {
			return true;
		}
		
		return allowedlist.contains(name.toLowerCase());
	}
	
	public LockData(LockData other) {
        this.owner = other.owner;
        this.allowedlist = new ArrayList<String>(other.allowedlist);
    }
}