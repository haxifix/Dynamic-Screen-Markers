package com.dynamicmarkers;

/** Saved per-profile group settings. Marker visibility is independent of the group gate. */
public final class MarkerGroup {
    private long id;
    private String name;
    private boolean enabled=true;
    private GroupCondition condition=GroupCondition.ALWAYS;

    public MarkerGroup() {}
    public MarkerGroup(long id,String name){this.id=id;this.name=name;}
    public long getId(){return id;}
    public String getName(){return name;}
    public void setName(String name){this.name=name;}
    public boolean isEnabled(){return enabled;}
    public void setEnabled(boolean enabled){this.enabled=enabled;}
    public GroupCondition getCondition(){return condition;}
    public void setCondition(GroupCondition condition){this.condition=condition;}
    public boolean isActive(GroupCondition current){return enabled&&(condition==GroupCondition.ALWAYS||condition==current);}
    @Override public String toString(){return name;}
}
