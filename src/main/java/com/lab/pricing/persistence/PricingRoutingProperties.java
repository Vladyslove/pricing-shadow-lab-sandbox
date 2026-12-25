package com.lab.pricing.persistence;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.workflow.routing.PricingMode;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "pricing.routing")
public class PricingRoutingProperties {

    private Source source = Source.DATABASE;
    private boolean killSwitchEnabled;
    private Map<Bucket, BucketSettings> buckets = new EnumMap<>(Bucket.class);

    public Source getSource() {
        return source;
    }

    public void setSource(Source source) {
        this.source = source;
    }

    public boolean isKillSwitchEnabled() {
        return killSwitchEnabled;
    }

    public void setKillSwitchEnabled(boolean killSwitchEnabled) {
        this.killSwitchEnabled = killSwitchEnabled;
    }

    public Map<Bucket, BucketSettings> getBuckets() {
        return buckets;
    }

    public void setBuckets(Map<Bucket, BucketSettings> buckets) {
        EnumMap<Bucket, BucketSettings> copy = new EnumMap<>(Bucket.class);
        copy.putAll(buckets);
        this.buckets = copy;
    }

    public enum Source {
        DATABASE, ENVIRONMENT
    }

    public static class BucketSettings {

        private PricingMode mode = PricingMode.LEGACY_ONLY;
        private int canaryPercentage;

        public PricingMode getMode() {
            return mode;
        }

        public void setMode(PricingMode mode) {
            this.mode = mode;
        }

        public int getCanaryPercentage() {
            return canaryPercentage;
        }

        public void setCanaryPercentage(int canaryPercentage) {
            this.canaryPercentage = canaryPercentage;
        }
    }
}
