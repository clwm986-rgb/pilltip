package com.example.pillmasterapp.data;

public class PillDto {
    private Long id;
    private String name;
    private String company;
    private String ingredient;
    private String dose;
    private String effect;
    private String imageUrl;

    private String shape;
    private String color;

    private String marking;

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getCompany() { return company; }
    public String getIngredient() { return ingredient; }
    public String getDose() { return dose; }
    public String getEffect() { return effect; }
    public String getImageUrl() { return imageUrl; }

    public String getShape() { return shape; }
    public String getColor() { return color; }

    public String getMarking() { return marking; }
}