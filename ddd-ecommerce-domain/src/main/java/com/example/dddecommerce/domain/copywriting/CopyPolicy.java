package com.example.dddecommerce.domain.copywriting;

import com.example.dddecommerce.domain.shared.DomainException;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 文案合规规约（领域服务/规约）。
 *
 * AI 接入的核心风险不是"生成不出来"，而是"生成了不能用的话"：
 * 价格承诺、绝对化用语、联系方式都可能带来法律与运营风险。
 * 这些规则属于【商品内容】这个业务域，必须放在领域层，而不是提示词里。
 * 提示词只是"第一道防线"，领域校验才是最终裁决。
 */
public class CopyPolicy {

    private static final List<String> BANNED_WORDS = List.of(
            "最", "第一", "顶级", "国家级", "世界级", "100%", "绝对", "永久", "全网最低", "史上");

    private static final Pattern PRICE_PATTERN =
            Pattern.compile("[¥￥$]\\s*\\d+|\\d+(\\.\\d+)?\\s*元");

    private static final Pattern CONTACT_PATTERN =
            Pattern.compile("1[3-9]\\d{9}|微信|加V|加微|QQ号?", Pattern.CASE_INSENSITIVE);

    /** 返回全部违规项；空列表表示合规。 */
    public List<String> violations(ProductCopy copy) {
        List<String> violations = new ArrayList<>();
        int titleLength = copy.title().length();
        if (titleLength < 4 || titleLength > 60) {
            violations.add("标题长度需在 4~60 字之间，实际 " + titleLength);
        }
        int descriptionLength = copy.description().length();
        if (descriptionLength < 20 || descriptionLength > 500) {
            violations.add("描述长度需在 20~500 字之间，实际 " + descriptionLength);
        }
        if (copy.sellingPoints().isEmpty()) {
            violations.add("至少需要 1 条卖点");
        }
        if (copy.sellingPoints().size() > 5) {
            violations.add("卖点不能超过 5 条");
        }
        copy.sellingPoints().forEach(point -> {
            if (point == null || point.isBlank()) {
                violations.add("卖点不能为空");
            } else if (point.length() > 30) {
                violations.add("卖点过长（最多 30 字）：" + point);
            }
        });

        String all = copy.title() + "\n" + copy.description() + "\n" + String.join("\n", copy.sellingPoints());
        BANNED_WORDS.stream()
                .filter(all::contains)
                .forEach(word -> violations.add("含绝对化/极限用语：" + word));
        if (PRICE_PATTERN.matcher(all).find()) {
            violations.add("文案中不得出现具体价格（价格由商品上下文维护，避免与售价不一致）");
        }
        if (CONTACT_PATTERN.matcher(all).find()) {
            violations.add("文案中不得出现联系方式（手机号/微信/QQ）");
        }
        return violations;
    }

    /** 不合规直接拒绝，并把全部违规项一次性反馈给调用方。 */
    public void assertCompliant(ProductCopy copy) {
        List<String> violations = violations(copy);
        if (!violations.isEmpty()) {
            throw new DomainException("AI 文案未通过合规校验：" + String.join("；", violations));
        }
    }
}
