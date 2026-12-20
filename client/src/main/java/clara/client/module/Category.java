package clara.client.module;

public enum Category {
    HUD("HUD"),
    PVP("PvP & Combate"),
    VISUAL("Visual & Câmera"),
    PERFORMANCE("Performance");

    private final String label;

    Category(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
