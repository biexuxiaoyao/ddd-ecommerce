package com.example.dddecommerce.interfaces.web;

import com.example.dddecommerce.application.copywriting.ProductCopyApplicationService;
import com.example.dddecommerce.application.copywriting.dto.CopyDraftDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 文案接口。
 * 注意：这里没有"直接发布"接口——发布只能通过人工审核后的事件流完成。
 */
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiCopyController {

    private final ProductCopyApplicationService productCopyApplicationService;

    /** 生成文案草稿（返回草稿ID，内容需再查询）。 */
    @PostMapping("/products/{productId}/copy-drafts")
    public ApiResponse<String> generate(@PathVariable String productId) {
        return ApiResponse.ok(productCopyApplicationService.generateDraft(productId));
    }

    /** 查看草稿详情（审核工作台）。 */
    @GetMapping("/copy-drafts/{draftId}")
    public ApiResponse<CopyDraftDTO> getDraft(@PathVariable String draftId) {
        return ApiResponse.ok(CopyDraftDTO.from(productCopyApplicationService.getDraft(draftId)));
    }

    /** 人工审核通过。 */
    @PostMapping("/copy-drafts/{draftId}/approve")
    public ApiResponse<Void> approve(@PathVariable String draftId, @RequestBody ReviewRequest request) {
        productCopyApplicationService.approve(draftId, request.reviewer());
        return ApiResponse.ok(null);
    }

    /** 人工驳回。 */
    @PostMapping("/copy-drafts/{draftId}/reject")
    public ApiResponse<Void> reject(@PathVariable String draftId, @RequestBody RejectRequest request) {
        productCopyApplicationService.reject(draftId, request.reviewer(), request.reason());
        return ApiResponse.ok(null);
    }

    public record ReviewRequest(String reviewer) {
    }

    public record RejectRequest(String reviewer, String reason) {
    }
}
