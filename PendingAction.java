

class PendingAction{
	enum Type {Lock,Unlock,Info,Add,Remove}
	Type type;
	String argument;
	
	public PendingAction(Type type, String argument) {
		this.type=type;
		
		if(argument != null) {
			this.argument = argument;
		}
	}
	
}