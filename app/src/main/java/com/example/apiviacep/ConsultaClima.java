package com.example.apiviacep;

import com.google.firebase.firestore.DocumentId;

public class ConsultaClima {
    @DocumentId
    public String id;
    public long data;
    public double latitude;
    public double longitude;
    public double temperatura;
    public double sensacao;
    public String condicao;
    public double vento;
    public String observacao;
    public boolean favorito;
}
