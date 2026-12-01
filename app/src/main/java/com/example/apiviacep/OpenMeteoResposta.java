package com.example.apiviacep;

import com.google.gson.annotations.SerializedName;

public class OpenMeteoResposta {
    public Current current;

    public static class Current {
        @SerializedName("temperature_2m")
        public double temperatura;
        @SerializedName("apparent_temperature")
        public double sensacao;
        @SerializedName("weather_code")
        public int codigo;
        @SerializedName("wind_speed_10m")
        public double vento;
    }
}
