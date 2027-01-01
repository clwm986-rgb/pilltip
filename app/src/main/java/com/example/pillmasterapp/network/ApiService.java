package com.example.pillmasterapp.network;

import com.example.pillmasterapp.data.PillDto;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface ApiService {

    @GET("/api/v1/pills/search")
    Call<List<PillDto>> searchPills(

            @Query("shape") String shape,
            @Query("color") String color,
            @Query("marking") String marking
    );

    @GET("/api/v1/pills/{id}")
    Call<PillDto> getPillDetail(
            @Path("id") Long id
    );
}
