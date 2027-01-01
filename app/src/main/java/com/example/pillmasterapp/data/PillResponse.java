package com.example.pillmasterapp.data;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public class PillResponse {

    private Response response;
    public Response getResponse() { return response; }
    public void setResponse(Response response) { this.response = response; }

    public static class Response {
        // 실제 데이터(body)를 담는 부분
        private Body body;
        public Body getBody() { return body; }
        public void setBody(Body body) { this.body = body; }
    }

    public static class Body {
        // 약품 정보 리스트(items)
        private List<Item> items;
        public List<Item> getItems() { return items; }
        public void setItems(List<Item> items) { this.items = items; }
    }

    public static class Item {
        // 약품명
        @SerializedName("ITEM_NAME")
        private String ITEM_NAME;

        // 알약 앞면에 새겨진 문자/숫자
        @SerializedName("PRINT_FRONT")
        private String PRINT_FRONT;

        // 알약 뒷면에 새겨진 문자/숫자
        @SerializedName("PRINT_BACK")
        private String PRINT_BACK;

        // 알약 모양 (예: 원형, 타원형, 삼각형 등)
        @SerializedName("DRUG_SHAPE")
        private String DRUG_SHAPE;

        // 알약 색상 (예: 흰색, 분홍색, 파란색 등)
        @SerializedName("COLOR_CLASS1")
        private String COLOR_CLASS1;

        public String getITEM_NAME() { return ITEM_NAME; }
        public void setITEM_NAME(String ITEM_NAME) { this.ITEM_NAME = ITEM_NAME; }

        public String getPRINT_FRONT() { return PRINT_FRONT; }
        public void setPRINT_FRONT(String PRINT_FRONT) { this.PRINT_FRONT = PRINT_FRONT; }

        public String getPRINT_BACK() { return PRINT_BACK; }
        public void setPRINT_BACK(String PRINT_BACK) { this.PRINT_BACK = PRINT_BACK; }

        public String getDRUG_SHAPE() { return DRUG_SHAPE; }
        public void setDRUG_SHAPE(String DRUG_SHAPE) { this.DRUG_SHAPE = DRUG_SHAPE; }

        public String getCOLOR_CLASS1() { return COLOR_CLASS1; }
        public void setCOLOR_CLASS1(String COLOR_CLASS1) { this.COLOR_CLASS1 = COLOR_CLASS1; }
    }
}


