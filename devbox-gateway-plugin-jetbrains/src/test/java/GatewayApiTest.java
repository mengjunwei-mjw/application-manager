import java.lang.reflect.*;
import java.net.*;
import java.nio.file.*;

public class GatewayApiTest {
    public static void main(String[] args) throws Exception {
        System.out.println("=== Gateway SshGatewayConnectionProvider 测试 ===\n");
        
        // 1. 找到 Gateway plugin jar
        Path gatewayJar = Paths.get(System.getProperty("user.home"), 
            "Applications/PyCharm.app/Contents/plugins/gateway-plugin/lib/gateway-plugin.jar");
        
        if (!Files.exists(gatewayJar)) {
            System.out.println("ERROR: Gateway jar not found at " + gatewayJar);
            return;
        }
        System.out.println("Found gateway jar: " + gatewayJar);
        
        // 2. 创建类加载器
        URL[] urls = new URL[] { gatewayJar.toUri().toURL() };
        URLClassLoader classLoader = new URLClassLoader(urls, null);
        
        // 3. 加载 SshGatewayConnectionProvider 类
        String className = "com.jetbrains.gateway.ssh.connection.SshGatewayConnectionProvider";
        System.out.println("\n--- Loading class: " + className + " ---");
        
        Class<?> providerClass = null;
        try {
            providerClass = Class.forName(className, false, classLoader);
        } catch (Exception e) {
            System.out.println("ERROR: Failed to load class: " + e.getMessage());
            e.printStackTrace();
            return;
        }
        System.out.println("Loaded class: " + providerClass);
        
        // 4. 查找 Companion 字段
        System.out.println("\n--- Finding Companion field ---");
        Field companionField = null;
        try {
            companionField = providerClass.getDeclaredField("Companion");
        } catch (Exception e) {
            System.out.println("ERROR: Companion field not found: " + e.getMessage());
            return;
        }
        companionField.setAccessible(true);
        Object companion = companionField.get(null);
        System.out.println("Companion object: " + companion);
        System.out.println("Companion class: " + (companion != null ? companion.getClass() : "null"));
        
        // 5. 列出原始类的所有声明方法（包括静态方法）
        System.out.println("\n--- Original class declared methods ---");
        for (Method method : providerClass.getDeclaredMethods()) {
            boolean isStatic = Modifier.isStatic(method.getModifiers());
            System.out.println("  " + method.getName() + "(" + method.getParameterCount() + ") static=" + isStatic);
        }
        
        // 6. 列出 Companion 类的所有声明方法
        System.out.println("\n--- Companion class declared methods ---");
        if (companion != null) {
            for (Method method : companion.getClass().getDeclaredMethods()) {
                System.out.println("  " + method.getName() + "(" + method.getParameterCount() + ")");
            }
        }
        
        // 7. 查找 connect 方法
        System.out.println("\n--- Finding connect method ---");
        
        // 方式1: 在原始类上查找静态方法
        Method staticConnectMethod = null;
        for (Method method : providerClass.getDeclaredMethods()) {
            if (method.getName().equals("connect") && Modifier.isStatic(method.getModifiers())) {
                staticConnectMethod = method;
                break;
            }
        }
        
        if (staticConnectMethod != null) {
            System.out.println("Found STATIC connect method on original class!");
            System.out.println("  Method: " + staticConnectMethod);
            System.out.print("  Parameter types: ");
            for (Class<?> pt : staticConnectMethod.getParameterTypes()) {
                System.out.print(pt.getName() + " ");
            }
            System.out.println();
        } else {
            System.out.println("No static connect method found on original class");
        }
        
        // 方式2: 在 Companion 类上查找
        Method companionConnectMethod = null;
        if (companion != null) {
            for (Method method : companion.getClass().getDeclaredMethods()) {
                if (method.getName().equals("connect")) {
                    companionConnectMethod = method;
                    break;
                }
            }
        }
        
        if (companionConnectMethod != null) {
            System.out.println("Found connect method on Companion class!");
            System.out.println("  Method: " + companionConnectMethod);
            System.out.print("  Parameter types: ");
            for (Class<?> pt : companionConnectMethod.getParameterTypes()) {
                System.out.print(pt.getName() + " ");
            }
            System.out.println();
        } else {
            System.out.println("No connect method found on Companion class");
        }
        
        // 8. 查找 isApplicable 方法
        System.out.println("\n--- Finding isApplicable method ---");
        Method isApplicableMethod = null;
        for (Method method : providerClass.getDeclaredMethods()) {
            if (method.getName().equals("isApplicable") && Modifier.isStatic(method.getModifiers())) {
                isApplicableMethod = method;
                break;
            }
        }
        
        if (isApplicableMethod != null) {
            System.out.println("Found STATIC isApplicable method!");
            System.out.println("  Method: " + isApplicableMethod);
            System.out.print("  Parameter types: ");
            for (Class<?> pt : isApplicableMethod.getParameterTypes()) {
                System.out.print(pt.getName() + " ");
            }
            System.out.println();
        } else {
            System.out.println("No static isApplicable method found");
        }
        
        System.out.println("\n=== 测试完成 ===");
    }
}
