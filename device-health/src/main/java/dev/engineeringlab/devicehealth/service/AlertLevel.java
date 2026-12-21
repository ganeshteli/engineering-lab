package dev.engineeringlab.devicehealth.service;

public enum AlertLevel {
    NORMAL("", "", false),
    WARNING("metric-card--warning", "Warning", true),
    CRITICAL("metric-card--critical", "Critical", true);

    private final String cssClass;
    private final String label;
    private final boolean active;

    AlertLevel(String cssClass, String label, boolean active) {
        this.cssClass = cssClass;
        this.label = label;
        this.active = active;
    }

    public String getCssClass() {
        return cssClass;
    }

    public String getLabel() {
        return label;
    }

    public boolean isActive() {
        return active;
    }
}
