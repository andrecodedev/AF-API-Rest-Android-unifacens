package com.example.apiviacep;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.gson.Gson;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private FusedLocationProviderClient gps;
    private FirebaseFirestore db;
    private ArrayAdapter<String> adapter;
    private final List<ConsultaClima> consultas = new ArrayList<>();

    private TextView tvLocalizacao, tvClima;
    private EditText etObservacao;
    private CheckBox cbFavorito, cbSoFavoritas;
    private Button btnSalvar;

    private Double latitude, longitude;
    private ConsultaClima atual;
    private ConsultaClima editando;

    private final ActivityResultLauncher<String> pedirPermissao =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), concedida -> {
                if (concedida) {
                    pegarLocalizacao();
                } else {
                    tvLocalizacao.setText("Localização: permissão negada");
                    aviso("Sem permissão de localização.");
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        gps = LocationServices.getFusedLocationProviderClient(this);
        db = FirebaseFirestore.getInstance();

        tvLocalizacao = findViewById(R.id.tvLocalizacao);
        tvClima = findViewById(R.id.tvClima);
        etObservacao = findViewById(R.id.etObservacao);
        cbFavorito = findViewById(R.id.cbFavorito);
        cbSoFavoritas = findViewById(R.id.cbSoFavoritas);
        btnSalvar = findViewById(R.id.btnSalvar);

        ListView lista = findViewById(R.id.lvConsultas);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1);
        lista.setAdapter(adapter);

        findViewById(R.id.btnLocalizar).setOnClickListener(v -> localizar());
        findViewById(R.id.btnConsultar).setOnClickListener(v -> consultarClima());
        btnSalvar.setOnClickListener(v -> salvar());
        cbSoFavoritas.setOnCheckedChangeListener((b, marcado) -> carregarLista());

        lista.setOnItemClickListener((p, v, pos, id) -> abrirParaEditar(consultas.get(pos)));
        lista.setOnItemLongClickListener((p, v, pos, id) -> {
            confirmarExclusao(consultas.get(pos));
            return true;
        });

        carregarLista();
    }

    private void aviso(String texto) {
        Toast.makeText(this, texto, Toast.LENGTH_LONG).show();
    }

    private void localizar() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            pegarLocalizacao();
        } else {
            pedirPermissao.launch(Manifest.permission.ACCESS_FINE_LOCATION);
        }
    }

    @SuppressWarnings("MissingPermission")
    private void pegarLocalizacao() {
        tvLocalizacao.setText("Localização: buscando...");
        gps.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener(loc -> {
                    if (loc == null) {
                        aviso("Não consegui a localização. Ligue o GPS.");
                        return;
                    }
                    latitude = loc.getLatitude();
                    longitude = loc.getLongitude();
                    tvLocalizacao.setText(String.format(Locale.US, "Localização: lat %.5f, lon %.5f", latitude, longitude));
                })
                .addOnFailureListener(e -> aviso("Falha no GPS: " + e.getMessage()));
    }

    private void consultarClima() {
        if (latitude == null) {
            aviso("Toque em Localizar primeiro.");
            return;
        }
        double lat = latitude;
        double lon = longitude;
        tvClima.setText("Clima: consultando...");

        new Thread(() -> {
            try {
                URL url = new URL(String.format(Locale.US,
                        "https://api.open-meteo.com/v1/forecast?latitude=%.5f&longitude=%.5f"
                                + "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m",
                        lat, lon));
                HttpURLConnection conexao = (HttpURLConnection) url.openConnection();
                if (conexao.getResponseCode() != 200) {
                    throw new RuntimeException("HTTP " + conexao.getResponseCode());
                }
                BufferedReader in = new BufferedReader(new InputStreamReader(conexao.getInputStream()));
                StringBuilder json = new StringBuilder();
                String linha;
                while ((linha = in.readLine()) != null) {
                    json.append(linha);
                }
                in.close();

                OpenMeteoResposta.Current clima = new Gson().fromJson(json.toString(), OpenMeteoResposta.class).current;
                ConsultaClima c = new ConsultaClima();
                c.latitude = lat;
                c.longitude = lon;
                c.temperatura = clima.temperatura;
                c.sensacao = clima.sensacao;
                c.condicao = condicao(clima.codigo);
                c.vento = clima.vento;

                runOnUiThread(() -> {
                    atual = c;
                    mostrarClima(c);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    tvClima.setText("Clima: falha na consulta");
                    aviso("Falha ao consultar o clima. Verifique a internet.");
                });
            }
        }).start();
    }

    private String condicao(int codigo) {
        if (codigo == 0) return "Céu limpo";
        if (codigo <= 3) return "Nublado";
        if (codigo <= 48) return "Neblina";
        if (codigo <= 67) return "Chuva";
        if (codigo <= 77) return "Neve";
        if (codigo <= 82) return "Pancadas de chuva";
        return "Tempestade";
    }

    private void mostrarClima(ConsultaClima c) {
        tvClima.setText(String.format(Locale.US,
                "Temperatura: %.1f°C | Sensação: %.1f°C\nCondição: %s | Vento: %.1f km/h",
                c.temperatura, c.sensacao, c.condicao, c.vento));
    }

    private void salvar() {
        String obs = etObservacao.getText().toString().trim();
        if (obs.isEmpty()) {
            etObservacao.setError("Digite uma observação");
            return;
        }

        if (editando != null) {
            db.collection("consultas").document(editando.id)
                    .update("observacao", obs, "favorito", cbFavorito.isChecked())
                    .addOnSuccessListener(v -> terminar("Consulta atualizada."))
                    .addOnFailureListener(e -> aviso("Erro ao atualizar."));
        } else if (atual == null) {
            aviso("Consulte o clima antes de salvar.");
        } else {
            atual.data = System.currentTimeMillis();
            atual.observacao = obs;
            atual.favorito = cbFavorito.isChecked();
            db.collection("consultas").add(atual)
                    .addOnSuccessListener(ref -> terminar("Consulta salva."))
                    .addOnFailureListener(e -> aviso("Erro ao salvar."));
        }
    }

    private void terminar(String mensagem) {
        aviso(mensagem);
        editando = null;
        atual = null;
        etObservacao.setText("");
        cbFavorito.setChecked(false);
        btnSalvar.setText("Salvar");
        tvClima.setText("Clima: sem consulta");
        carregarLista();
    }

    private void abrirParaEditar(ConsultaClima c) {
        editando = c;
        mostrarClima(c);
        etObservacao.setText(c.observacao);
        cbFavorito.setChecked(c.favorito);
        btnSalvar.setText("Atualizar");
    }

    private void confirmarExclusao(ConsultaClima c) {
        new AlertDialog.Builder(this)
                .setTitle("Excluir consulta?")
                .setPositiveButton("Sim", (d, w) -> db.collection("consultas").document(c.id).delete()
                        .addOnSuccessListener(v -> terminar("Consulta excluída."))
                        .addOnFailureListener(e -> aviso("Erro ao excluir.")))
                .setNegativeButton("Não", null)
                .show();
    }

    private void carregarLista() {
        db.collection("consultas").orderBy("data", Query.Direction.DESCENDING).get()
                .addOnSuccessListener(snap -> {
                    consultas.clear();
                    adapter.clear();
                    for (ConsultaClima c : snap.toObjects(ConsultaClima.class)) {
                        if (cbSoFavoritas.isChecked() && !c.favorito) continue;
                        consultas.add(c);
                        String dataHora = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(new Date(c.data));
                        adapter.add(String.format(Locale.US, "%s%s | %.1f°C | %s\nLat %.5f, Lon %.5f\nObs: %s",
                                c.favorito ? "★ " : "", dataHora, c.temperatura, c.condicao,
                                c.latitude, c.longitude, c.observacao));
                    }
                })
                .addOnFailureListener(e -> aviso("Erro ao carregar a lista."));
    }
}
