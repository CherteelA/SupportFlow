package Group6.SupportFlow.service;


import Group6.SupportFlow.DTO.RecordDTO;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.sheets.v4.Sheets;
import com.google.api.services.sheets.v4.SheetsScopes;
import com.google.api.services.sheets.v4.model.ValueRange;
import com.google.auth.http.HttpCredentialsAdapter;
import com.google.auth.oauth2.GoogleCredentials;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@Slf4j
@Service
public class GoogleSheetsService {
    private final String spreadsheetId;
    private final String jsonPath;
    private final Sheets sheets;
    private final ResourceLoader resourceLoader;
    public GoogleSheetsService(
            @Value("${app.google.table.spreadsheet-id}") String spreadsheetId,
            @Value("${app.google.table.json-path}") String jsonPath, ResourceLoader resourceLoader) throws GeneralSecurityException, IOException {
        this.spreadsheetId = spreadsheetId;
        this.jsonPath = jsonPath;
        this.resourceLoader = resourceLoader;
        this.sheets = createSheetsService();
    }

    private Sheets createSheetsService() throws IOException, GeneralSecurityException {
        log.debug("try to get Sheets, Method getSheetsService");
        Resource resource = resourceLoader.getResource(jsonPath);
        InputStream in = resource.getInputStream();

        if(in == null){
            throw new NullPointerException("Google Agent json file not found");
        }
        GoogleCredentials googleCredentials = GoogleCredentials.fromStream(in)
                .createScoped(Collections.singleton(SheetsScopes.SPREADSHEETS));

        return new Sheets.Builder(GoogleNetHttpTransport.newTrustedTransport(),
                GsonFactory.getDefaultInstance(),
                new HttpCredentialsAdapter(googleCredentials))
                .setApplicationName("test").build();
    }


    public synchronized int addRow(RecordDTO recordDTO) throws IOException {
        log.debug("try to add row, where title = {}, Method addRow", recordDTO.getTitle());

        String rangeA = "Лист1!A:A";
        ValueRange response = sheets.spreadsheets().values()
                .get(spreadsheetId, rangeA)
                .execute();

        List<List<Object>> values = response.getValues();
        int nextId = 1;

        if (values != null && values.size() > 1) {
            String lastIdValue = values.get(values.size() - 1).get(0).toString();
            try {
                nextId = Integer.parseInt(lastIdValue) + 1;
            } catch (NumberFormatException e) {
                log.error("Cannot parse last messageId to Integer, Method addRow");
                throw new RuntimeException("Message wasn`t added");
            }
        }

        String dateNow = recordDTO.getDate().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

        List<Object> rowData = Arrays.asList(
                nextId,
                recordDTO.getTitle(),
                recordDTO.getDescription(),
                dateNow
        );


        ValueRange appendBody = new ValueRange()
                .setValues(Collections.singletonList(rowData));


        sheets.spreadsheets().values()
                .append(spreadsheetId, "Лист1!A1", appendBody)
                .setValueInputOption("RAW")
                .execute();

        log.debug("new string was added, where title = {}, Method addRow", recordDTO.getTitle());
        return nextId;
    }

}


