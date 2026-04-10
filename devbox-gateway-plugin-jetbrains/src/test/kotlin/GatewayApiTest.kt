package com.aliyun.devbox.gateway.test

import java.lang.reflect.*
import java.net.*
import java.nio.file.*

fun main() {
    println("=== Gateway SshGatewayConnectionProvider 测试 ===\n")
    
    // 1. 找到 Gateway plugin jar
    val gatewayJar = Paths.get(System.getProperty("user.home"), 
        "Applications/PyCharm.app/Contents/plugins/gateway-plugin/lib/gateway-plugin.jar")
    
    if (!Files.exists(gatewayJar)) {
        println("ERROR: Gateway jar not found at $gatewayJar")
        return
    }
    println("Found gateway jar: $gatewayJar")
    
    // 2. 创建类加载器
    val urls = arrayOf(gatewayJar.toUri().toURL())
    val classLoader = URLClassLoader(urls, null as ClassLoader?)
    
    // 3. 加载 SshGatewayConnectionProvider 类
    val className = "com.jetbrains.gateway.ssh.connection.SshGatewayConnectionProvider"
    println("\n--- Loading class: $className ---")
    
    val providerClass: Class<*> = try {
        Class.forName(className, false, classLoader)
    } catch (e: Exception) {
        println("ERROR: Failed to load class: ${e.message}")
        return
    }
    println("Loaded class: $providerClass")
    
    // 4. 查找 Companion 字段
    println("\n--- Finding Companion field ---")
    val companionField = try {
        providerClass.getDeclaredField("Companion")
    } catch (e: Exception) {
        println("ERROR: Companion field not found: ${e.message}")
        return
    }
    companionField.isAccessible = true
    val companion = companionField.get(null)
    println("Companion object: $companion")
    println("Companion class: ${companion?.javaClass}")
    
    // 5. 列出原始类的所有声明方法（包括静态方法）
    println("\n--- Original class declared methods ---")
    providerClass.declaredMethods.forEach { method ->
        val isStatic = Modifier.isStatic(method.modifiers)
        println("  ${method.name}(${method.parameterCount}) static=$isStatic")
    }
    
    // 6. 列出 Companion 类的所有声明方法
    println("\n--- Companion class declared methods ---")
    companion?.javaClass?.declaredMethods?.forEach { method ->
        println("  ${method.name}(${method.parameterCount})")
    }
    
    // 7. 查找 connect 方法
    println("\n--- Finding connect method ---")
    
    // 方式1: 在原始类上查找静态方法
    val staticConnectMethod = providerClass.declaredMethods.find { 
        it.name == "connect" && Modifier.isStatic(it.modifiers)
    }
    
    if (staticConnectMethod != null) {
        println("Found STATIC connect method on original class!")
        println("  Method: $staticConnectMethod")
        println("  Parameter types: ${staticConnectMethod.parameterTypes.map { it.name }}")
    } else {
        println("No static connect method found on original class")
    }
    
    // 方式2: 在 Companion 类上查找
    val companionConnectMethod = companion?.javaClass?.declaredMethods?.find { 
        it.name == "connect"
    }
    
    if (companionConnectMethod != null) {
        println("Found connect method on Companion class!")
        println("  Method: $companionConnectMethod")
        println("  Parameter types: ${companionConnectMethod.parameterTypes.map { it.name }}")
    } else {
        println("No connect method found on Companion class")
    }
    
    // 8. 查找 isApplicable 方法
    println("\n--- Finding isApplicable method ---")
    val isApplicableMethod = providerClass.declaredMethods.find { 
        it.name == "isApplicable" && Modifier.isStatic(it.modifiers)
    }
    
    if (isApplicableMethod != null) {
        println("Found STATIC isApplicable method!")
        println("  Method: $isApplicableMethod")
        println("  Parameter types: ${isApplicableMethod.parameterTypes.map { it.name }}")
    } else {
        println("No static isApplicable method found")
    }
    
    println("\n=== 测试完成 ===")
}
