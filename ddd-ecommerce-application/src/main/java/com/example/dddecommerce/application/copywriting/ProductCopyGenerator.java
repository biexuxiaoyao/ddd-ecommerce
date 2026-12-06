package com.example.dddecommerce.application.copywriting;

/**
 * 文案生成端口（Port）——应用层定义"我需要什么能力"，基础设施层用 Spring AI 实现。
 *
 * 为什么端口放在应用层而不是领域层？
 * 生成文案本身没有业务不变量，真正的不变量（合规、状态机）在领域层；
 * 把外部 AI 能力挡在应用层，领域模型可以对 AI 一无所知。
 */
public interface ProductCopyGenerator {

    GeneratedCopy generate(CopyGenerationRequest request);
}
