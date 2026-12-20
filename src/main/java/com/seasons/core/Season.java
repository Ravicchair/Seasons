package com.seasons.core;

public enum Season {
    SPRING("Spring", new String[]{"March", "April", "May"}, 1.0),
    SUMMER("Summer", new String[]{"June", "July", "August"}, 1.5),
    AUTUMN("Autumn", new String[]{"September", "October", "November"}, 1.0),
    WINTER("Winter", new String[]{"December", "January", "February"}, 0.25);

    private final String displayName;
    private final String[] months;
    private final double cropGrowthMultiplier;

    Season(String displayName, String[] months, double cropGrowthMultiplier) {
        this.displayName = displayName;
        this.months = months;
        this.cropGrowthMultiplier = cropGrowthMultiplier;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getMonthName(int monthIndex) {
        return months[Math.max(0, Math.min(2, monthIndex))];
    }

    public double getCropGrowthMultiplier() {
        return cropGrowthMultiplier;
    }

    public Season next() {
        return values()[(this.ordinal() + 1) % values().length];
    }
}