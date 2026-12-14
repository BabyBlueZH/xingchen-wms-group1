package org.jeecg.modules.wms.wave.service;

import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * S 型拣货路径排序器：
 * 按巷道编号升序遍历；奇数巷道内按货架/列号升序行进，偶数巷道内按货架/列号降序折返，
 * 避免拣货员在巷道间重复折返，显著缩短行走距离。
 */
@Component
public class SPathOptimizer {

    private static final Pattern CODE_PATTERN = Pattern.compile("([A-Za-z]*)(\\d+)[-_](\\d+)(?:[-_](\\d+))?");

    public record LocationCoord(int aisle, int rack, int layer, String rawCode) {
    }

    public LocationCoord parseLocation(String locationCode) {
        if (locationCode == null || locationCode.isBlank()) {
            return new LocationCoord(Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, "");
        }
        Matcher matcher = CODE_PATTERN.matcher(locationCode.trim());
        if (matcher.find()) {
            int aisle = Integer.parseInt(matcher.group(2));
            int rack = Integer.parseInt(matcher.group(3));
            int layer = matcher.group(4) != null ? Integer.parseInt(matcher.group(4)) : 1;
            return new LocationCoord(aisle, rack, layer, locationCode.trim());
        }
        return new LocationCoord(Integer.MAX_VALUE, 0, 0, locationCode.trim());
    }

    /**
     * 对任意带库位编码的对象列表执行 S 型路径排序
     */
    public <T> List<T> sortBySPath(List<T> items, Function<T, String> locationExtractor) {
        if (items == null || items.size() <= 1) {
            return items == null ? Collections.emptyList() : new ArrayList<>(items);
        }
        List<T> result = new ArrayList<>(items);
        result.sort((a, b) -> {
            LocationCoord ca = parseLocation(locationExtractor.apply(a));
            LocationCoord cb = parseLocation(locationExtractor.apply(b));
            if (ca.aisle() != cb.aisle()) {
                return Integer.compare(ca.aisle(), cb.aisle());
            }
            // 奇数巷道正向升序，偶数巷道反向降序（S 型折返）
            boolean ascending = (ca.aisle() % 2 != 0);
            int rackCmp = ascending
                    ? Integer.compare(ca.rack(), cb.rack())
                    : Integer.compare(cb.rack(), ca.rack());
            if (rackCmp != 0) {
                return rackCmp;
            }
            int layerCmp = Integer.compare(ca.layer(), cb.layer());
            if (layerCmp != 0) {
                return layerCmp;
            }
            return ca.rawCode().compareTo(cb.rawCode());
        });
        return result;
    }

    /**
     * 将排序后的库位序列格式化为可视化路径字符串（如：A01-01-01 -> A01-03-01 -> A02-04-01 -> A02-01-01）
     */
    public String formatRoute(List<String> sortedLocations) {
        if (sortedLocations == null || sortedLocations.isEmpty()) {
            return "";
        }
        return String.join(" -> ", sortedLocations);
    }
}
