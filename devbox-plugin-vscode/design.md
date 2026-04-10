# 一键vscode远程连接ECS方案

## 服务端免密登录设置

ECS必须有公网IP且安全组开放22端口

### Option1：控制台代码或者后端代码生成密钥对
1. 代码生成密钥对
2. 通过云助手命令设置服务器sshd
  - 允许公钥验证
  - 允许root登录
  - 将公钥加入到.ssh/authorized_keys
  - 重启sshd服务
3. 代码已拿到私钥内容

### Option2：ECS服务器内生成密钥对
1. 通过云助手命令设置服务器sshd
  - 生成密钥对ssh-keygen -t ed25519 -f ~/my_cloud_key （所有配置完成后可删除）
  - 允许公钥验证/etc/ssh/sshd_config 
  - 允许root登录/etc/ssh/sshd_config 
  - 将公钥加入到.ssh/authorized_keys
  - 重启sshd服务
2. 通过云助手命令获取到私钥内容

### Option3: 调用密钥对OpenAPI生成密钥对 
1. 通过OpenAPI生成密钥对
  - 创建ECS的时候就可以选择绑定此密钥对登录
  - 限制：绑定密钥对需重启实例；绑定后默认不允许密码登录
2. CreateKeyPair会返回私钥内容

## 客户端配置
1. 本地安装vscode插件，这个插件会在vscode注册一个url。
2. 等插件正式在vscode市场发布后，打开vscode链接会自动下载安装插件
3. 页面通过vscode://地址打开vscode插件，vscode://地址上增加base64编码后的私钥内容
  举例：
  ```
  vscode://aliyun.applicationmanager?sshDomain=root%40112.124.49.67&sshPort=22&base64PrivateKey=LS0tLS1CRUdJTiBPUEVOU1NIIFBSSVZBVEUgS0VZLS0tLS0KYjNCbGJuTnphQzFyWlhrdGRqRUFBQUFBQkc1dmJtVUFBQUFFYm05dVpRQUFBQUFBQUFBQkFBQUFNd0FBQUF0emMyZ3RaVwpReU5UVXhPUUFBQUNDNThSODRaUEpUYjNuWlRSa1FNZnlFZ3UwcVd6b2dLa0pDdTh1NXpuU3BCZ0FBQUtCODRvVFZmT0tFCjFRQUFBQXR6YzJndFpXUXlOVFV4T1FBQUFDQzU4Ujg0WlBKVGIzblpUUmtRTWZ5RWd1MHFXem9nS2tKQ3U4dTV6blNwQmcKQUFBRUJrV09GMWlxeWkvaHJPZ3c4R0gveGdOUkRGak9mamZPVllFd3dHMDRUbXBMbnhIemhrOGxOdmVkbE5HUkF4L0lTQwo3U3BiT2lBcVFrSzd5N25PZEtrR0FBQUFISEp2YjNSQWFWcGljREUyZERsdU4zTTNNWEU1Y3pGME16VnVjMW9CCi0tLS0tRU5EIE9QRU5TU0ggUFJJVkFURSBLRVktLS0tLQo%3D&sshHostLabel=test-server&workingDir=%2Froot
  ```
4. vscode插件打开后会将私钥配置到本地ssh里
5. 插件会打开remote ssh免密登录到远程ECS服务器

## 测试
打开test.html，按提示进行测试

![方案](./demo1.png)
![demo](./demo2.png)