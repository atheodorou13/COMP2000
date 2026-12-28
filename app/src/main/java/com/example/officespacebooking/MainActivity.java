
package com.example.officespacebooking;

import android.os.Bundle;
import android.content.Intent;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

public class MainActivity extends AppCompatActivity {

    private BookingDatabaseHelper dbHelper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);

               // Initialise the local SQLite database
        // on a background thread.
        new Thread(() -> {
            dbHelper = new BookingDatabaseHelper(
                    getApplicationContext()
            );

            dbHelper.getWritableDatabase();


        }).start();

        // Login button navigation
        findViewById(R.id.btnLogin).setOnClickListener(v -> {
            startActivity(new Intent(
                    MainActivity.this,
                    EmployeeHomeActivity.class
            ));
        });

        // Handle screen insets
        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.main),
                (v, insets) -> {
                    Insets systemBars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                    );

                    v.setPadding(
                            systemBars.left,
                            systemBars.top,
                            systemBars.right,
                            systemBars.bottom
                    );

                    return insets;
                }
        );
    }
}
