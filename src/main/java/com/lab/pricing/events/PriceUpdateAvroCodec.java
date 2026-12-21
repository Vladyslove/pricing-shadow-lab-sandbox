package com.lab.pricing.events;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.Objects;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericDatumReader;
import org.apache.avro.generic.GenericDatumWriter;
import org.apache.avro.generic.GenericRecord;
import org.apache.avro.io.BinaryDecoder;
import org.apache.avro.io.BinaryEncoder;
import org.apache.avro.io.DecoderFactory;
import org.apache.avro.io.EncoderFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class PriceUpdateAvroCodec {

    private static final String SCHEMA_PATH = "avro/price-update-event.avsc";
    private final Schema schema;

    public PriceUpdateAvroCodec() {
        try (var schemaStream = new ClassPathResource(SCHEMA_PATH).getInputStream()) {
            this.schema = new Schema.Parser().parse(schemaStream);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load Avro price-update schema.", exception);
        }
    }

    public byte[] encode(PriceUpdateEvent event) {
        Objects.requireNonNull(event, "event must not be null");
        GenericRecord record = new GenericData.Record(schema);
        record.put("eventId", event.eventId());
        record.put("sku", event.sku());
        record.put("amount", event.amount().toPlainString());
        record.put("currency", event.currencyCode());
        record.put("version", event.version());
        record.put("occurredAt", event.occurredAt().toString());

        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            BinaryEncoder encoder = EncoderFactory.get().binaryEncoder(output, null);
            new GenericDatumWriter<GenericRecord>(schema).write(record, encoder);
            encoder.flush();
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not encode Avro price-update event.", exception);
        }
    }

    public PriceUpdateEvent decode(byte[] payload) {
        Objects.requireNonNull(payload, "payload must not be null");
        try (ByteArrayInputStream input = new ByteArrayInputStream(payload)) {
            BinaryDecoder decoder = DecoderFactory.get().binaryDecoder(input, null);
            GenericRecord record =
                    new GenericDatumReader<GenericRecord>(schema).read(null, decoder);
            if (!decoder.isEnd()) {
                throw new IllegalArgumentException("Avro payload contains trailing bytes.");
            }
            return new PriceUpdateEvent(record.get("eventId").toString(),
                    record.get("sku").toString(),
                    new java.math.BigDecimal(record.get("amount").toString()),
                    record.get("currency").toString(), (Long) record.get("version"),
                    Instant.parse(record.get("occurredAt").toString()));
        } catch (IOException | RuntimeException exception) {
            if (exception instanceof IllegalArgumentException invalidEvent) {
                throw invalidEvent;
            }
            throw new IllegalArgumentException("Could not decode Avro price-update event.",
                    exception);
        }
    }
}
