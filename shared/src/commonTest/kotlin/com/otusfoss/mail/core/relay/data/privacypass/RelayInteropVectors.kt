package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.testing.hex

/**
 * The Otus relay's interop vectors (relay-server `testdata/privacypass/vectors.json`), which the Go
 * issuer accepts: the fixed challenge of `relay.otusfoss.com`, its test key, three issuances with
 * fixed randomness, and a solved proof of work. Each issuance holds the nonce, salt, blind (r),
 * TokenRequest, blind signature, and token, in a row. The batch request and response are each
 * `0x0003` and the three requests, and the three blind signatures, in order.
 */
internal object RelayInteropVectors {
    const val ISSUER = "relay.otusfoss.com"
    const val CHALLENGE_BASE64URL = "AAIAEnJlbGF5Lm90dXNmb3NzLmNvbQAAEnJlbGF5Lm90dXNmb3NzLmNvbQ=="
    val challengeDigest = hex("cd4f83b98a652133bf1b14afaba2a490abe2d2665040f1260e191d3fb3e1d360")
    const val NOT_BEFORE = 1764547200L
    const val TRUNCATED_KEY_ID = 106
    val keyId = hex("1540d3367a4ffb44ac0bd1c97285e73758f760989c3c00226118ca27e685456a")

    /** The `token-key` of the directory, base64url with padding as the relay writes it. */
    val tokenKey =
        """
        MIIBUjA9BgkqhkiG9w0BAQowMKANMAsGCWCGSAFlAwQCAqEaMBgGCSqGSIb3DQEBCDALBglghkgBZQMEAgKiAwIBMAOCAQ8AMIIB
        CgKCAQEAu8NKzejghCXeaNF6XVOpD6mqv4K1wIDGu7b9mwK_nbmy0u6phRInKbBpML6RsTwyL6Qb6OeJcZYLU-LH4fT2rHuv3Dk1
        9P2fXRNTuZkNy-c129RSpF5Fwl4W9WJz9IDrGqM3y_HiS0M4jLQIxZ8iPvfVGZxgJhnbDBbxp0jc8YCgA9i80XPMR5nBMkwZUpy2
        WGbG6XFLAQiFNxDJBYRuS3i2UTqkKSUkw3Tv8p_N6YgM6m7OvqFd1j1ah0XpdAqMsg4kxyCfk_7FICd1hpVM-C9u082zf31vhiXU
        dU3wBV0dsVK_mLJWe7QybZxOzpSKVfrjpDBZbYZMbs5Qr4WhXQIDAQAB
        """.filterNot(Char::isWhitespace)

    val issuances =
        listOf(
            hex(
                """
                97113a77d4917c6e2b0f05a5fa728706a3b7f2ef68e2430b8c24bf249a0ee5ea62c1f2e566fc40754f6a5169e9494616b531
                d2570746497570fb55b7539510151fe36c4023cea1d34c0a5cdc6de2fd51184a7d96c6a30366b284c9190d2d0704543ba6fb
                3565ac3b42f6349e6d38e0325be73d50ee658083aec3b95d0d594cdc305ca7c812d432a844bea853d92810b7050ca4cd2f96
                cabe58d3c3c096f9893331c079af63c002db41673f3873270bed994ce837271b4325cc30d357040c768def12217769a789dc
                15fc249019f124da9fff4d6a69ba3a2d582786c99f1d34b5c9b41e9faa307a140ea45e2a2965a12a433a44ed5bb81bc0c168
                f0a260724580c43570b1758ce3c741fd9eb382f654e0fff34ae03eb20c48675ad4d955a0a128523e08d734c2c6445fbd3cdb
                6cf92d2fc1ebe0f6770825b93468dd1b452c1e525b7033f935f5b56a66d6745c88d4d25200026a943b6acb7aeb1a444d30b2
                9f42d7ed855d6994b13c63629ada8b8b4625f6487f80b5b13b79374af01f6d4149ec3cead5abd4f83e0e552c4e171ed33cb4
                5807cf4e699613dd3e2f2ab73fa8790802df7aba4e918ff3dc5272b5caaa11896166ba97f57e37e80f0d919f0f73e9cf774e
                6fa550ef6bb7d0ceefca557084e4478cd66bbee3544b096b1baab8bebffd556d1db0229fba5e8b6d6a1e131022817e6d2909
                b3b355678104ea0321eba2c6120be13ee67c4deef09df4fe0d46aec24146da781cc95b93105de59e134c6f89468908451e3b
                1c851d20820e5ae7de29e6c66178519043dc4fe600a62756d16029f7a3b03c6e67ee93e4a1c117c65bbed8438d8b8e787985
                4014c1e59be20a45d99c684451216176042ac06ef3722e87844fda935841d85c07b04cd36a47de22e758461d19a81c126f03
                c099d297244b4e2729553535ec206d7186dd69250942b55fb8d76fe3067a9acea21cd006131dfbf1c87b112e6e8059b27c67
                b73eccf037d8a0cca9b8b4278c00537190f110331fc8c418f400c4b8215a26056d1f90c86b31df4eccc9441503bf5a160a97
                acd2c915a7a50b0bdf6aff385bde7102aa83557f3c9b9cf6cbb0a2ab5bbcce1e121d20c4cbc03177442460c8773ef9f1da1b
                c6094c05c7b2963165e352809f83ea67d18f29a63e093971687135b91c7e38c6c0a69122b112db6fd4ed82a596c4df438d3f
                a9000297113a77d4917c6e2b0f05a5fa728706a3b7f2ef68e2430b8c24bf249a0ee5eacd4f83b98a652133bf1b14afaba2a4
                90abe2d2665040f1260e191d3fb3e1d3601540d3367a4ffb44ac0bd1c97285e73758f760989c3c00226118ca27e685456a44
                783e0beea9209b757c3ef0b4c56d89c519e68028df6a4fb85ca924871790fc91ddd92c46d41a223abe0cd9751f8ee8612f1a
                9aa52c27c89579e9fea8d538431f07d5722109c17c2eda943ee0bc87198ebff08de12dba153e95483bc7d5f1dd16dd8ca14d
                d674aaf13d6322dc274abeec4720f184edd7a589a8387221e3ebf345de8c05c20a6183360ed5eb42960453eaccbcbc936f02
                1a655106597988fafb0d4e955551fe971d4d7b5d8e9b2ff2faa94943fc49ff0c2344811ab6490a7749b6f9e84a47e084263a
                e3a84a8550f002941f8fc7eadc015b9058929d8351afef69defbf327bc62503bdc30c2bd7c6aa41c5b853a4d60fe78c3fc43
                3f0b26c53b
                """,
            ),
            hex(
                """
                4a1fc912b78483e8e41207d7b3d5393eb8a60525eb3d2bc38ad1619a060ab6d266244a7789914ff9bd1daa16f2154ab5ac72
                895d8d504a96bc6f51963086057e40cd14ef713e0be2fbbf51247ef82c468edfdae40f437aeb7012d5c4357ff1979f196d57
                5cc7b4a46410d6af9bd180d618ba210bd9c46a405237a33f3267032d24fce9c49bb8574eb71ea09ea4e0fd184029425978e9
                a6e29d0bcd10a38fad61ff8236c66a84096e11bce85b0e927dbc25f7074f2580c4bf4662c9d5af1745c43dfaf560dda7d89d
                6674855a6408fa4001e30d2a9b179b9624d7477543311dcf2ee2ab518003dbcc510aa849721ee831dd9cfa80d7f46334c870
                87e66ef28ccdd12fa55ff87407174660807c59d4846280abdcefc71b2f1c5cc26e6e699733ed1f0d9869a3809cbaf4bd7f64
                337669441060d0a749ded9d05b8b9bae1c33a288f5cfdb11a4348b4a15f47c4bcb2f1ac600026a9672a493a26b4d1b32ce67
                2afe4a778f71b754e732bafe818abb5e1d8d7d8c7a8ea09e65f12eb6f2cbcf3989fa97c8cd6613944eee3fb434beb9e8e7d8
                c000e119bfc91737341af2bc39278bc0856dfdba35e58339fd25936f66ed7a4fb72cc219368e0a40a22e3acf8bcaefec1672
                29a89fec7dca9319c1dd8e3dfe8ee95ed29c36210437c0a5f1564ec64c6f9d70be2473c16bbc607e30618e353820d8353f29
                0319f36d2b3e62c860c3362dcfe3c1fcf54ac230786edc5265e947e085fdd1264dd0c4ce01325667334312bc905727f0e23a
                efb0707508b429f4c9e5fe4d0543566d2d439a6f4bf0b26fd91c132cd70bcb58887644ec4407e194788d0810d672aba06ba1
                426c5cd541b9f0ab163d9efa6cfaeabfa8ac53e972dd6452098a9cf85287ead78d3b9bfd5e027c15722e88e0ca7d66871171
                b6d557a26fb8af6621d166b6c43b1f0da59a7f0921b301a93733041b8d35203e073d777ca290ab27826ca3a395d21c7f347c
                b9b4fc0df93a054f22e76ab843cfb8fe70da68bd0a7df02dfaad21bf9168decc767c434fd6b4be1154aaed4da5658a9ae070
                141b05ca5e88a2fcef4aa3559a2088eed44d021eebf1e8db702b4fdf5cedb8babb8d0d3b67f47ef639967f1b2eccd6baaddb
                80e630e6017a86583c27cf5b775789eb94ab6d9dcd5b3f6768fbb2e0050ccec3e66381c4fc0fcf3a7e794a955bab3211d66a
                a700024a1fc912b78483e8e41207d7b3d5393eb8a60525eb3d2bc38ad1619a060ab6d2cd4f83b98a652133bf1b14afaba2a4
                90abe2d2665040f1260e191d3fb3e1d3601540d3367a4ffb44ac0bd1c97285e73758f760989c3c00226118ca27e685456a00
                9def307d9998a6e42b7bf75f675fadb9c6fc4cc21321075c7b728776f75fac4766663f263fc5721ee58f362ddc623f5ca4be
                ba2979d63fbf9fd355db5fdce838490dfca9676727a7a8a62a4404dc750afb76118029a1e25f5754e3ceb20c258a284ef6e3
                13675468ea26902a6d36f2a81fd7ef94aae9eef9d62e978c62d484ef6a865e0fe0e093854ad0236ae803d6dc8404c288539f
                4522fdd3deba49f641e4b2725e719af8bf64a27c86a367422648203cf7b1b869293910c93b60a2c36ef600aebe799a31e0d3
                2de97a1e6594539f721ef45cbec50386eeeddf360174627389fd2a549d92c5f1e2a3953b8e52aad22c754a7080a322796e76
                a59c954437
                """,
            ),
            hex(
                """
                93780e93583fdf3ac0a1e7fa9fd3983592af451c9eac3701904bc119900fdf41fbfbf656f7c35a67b5de15ffecd99056e3c2
                067584c03688407ea9e5c3bcd16c3825fe8ef1ab132e5ed45912c74438b1726e676bd3c4c278caf20660f9a7b09a677d6da7
                30bc6103ef00416ebacc67692b5488e6122c2df6d330a91c276b4338be0eb33ea30d2f5470a632d0ee21d09a0ee3e0a72075
                070a4fc145b69a228eff2a8f2d151d251f62f5fbebcb83cfbeeab733ab3884c46bbd8a9da779dad5f6df99d0522636534bab
                8c1effeea522d79917b23a87bb690febd319fef75948e0b4b9ce6a3c3369f681a888af177b777f2a07d763f2d767d88655c0
                74f905b094075afe981335c347a880cf7e9ec38836eeddb105ec1e19aa0e219ba15ba50af025300225ff8c284b6c920568fe
                79ef1dd2f01b7f4ebd8280da7ad411d97fbc6f0bdc8134ea072a5185414c9ca588376ac800026a754f9d7bb424f63791d5dc
                2afce03da84495404c82015d166f8e754dabad042033f30f5068d455ce61248116f25a62f3a12f55e814d9ac276cb7bb042a
                b6505b7fafe0683cd507ceb5c248dece18d60453d99e777aab7fa12b842043619107d8a4ac312efabc0089e3aa3fde1a8673
                9ecb17c4247272b64040795c3481e08a5d73bea0d95c4c357158606dff42312690d6a5d165d590f29d9db789ba731eb1c34c
                8766f433a01d74ca2ab1e290e7601a91fcd7b79660e662984984acfc7d5cee8b057e0664e0215fdd8a10d24b7385e8749ee9
                0d19d09e44040d6a1650456ac5e78e333ee3117c5a74e55181dc3563125cb31e4985b4cf23580779af670bce75baa71566ea
                574fd940c31302a97ddb2912004e617e9c8c25b30f190282fd8d5a6caab3c12049a92b377d07f65b943f90b7b416d121d848
                e0a41c62679746147421df776059c00ebb1ae80a4c2523f4462510cd2b893d3716f1aac3a2c611bf4076caff4b9039db119c
                d557eab90af2b10a70ea2bde1dcd8165bdcc66f570d4b2664c7b46ebebb31cb897be6a06f72ff241d76740d69e0e36bbc3a9
                855c197b55d51165b897d3a77248294d3f4f5d2f24eb9a9b83ee92cd9aac7fb7786d6c4812004ae46cdff9cf6264a0457dd0
                54d382af79e7f327136a74f05f1351f2babd1c232b0e7f2b49ab92ab5d6271563a39833a599dbb07651993c4b9d4ab346126
                51000293780e93583fdf3ac0a1e7fa9fd3983592af451c9eac3701904bc119900fdf41cd4f83b98a652133bf1b14afaba2a4
                90abe2d2665040f1260e191d3fb3e1d3601540d3367a4ffb44ac0bd1c97285e73758f760989c3c00226118ca27e685456a68
                a0dc53633063560a004ac947b4706f5c1762e534d8d6817d57198df5eed9a6d4e70f66efd13c2120d606553e7c39007cd806
                d063ef755c6b097fa7032e727a07198fd1affb0676748f44ad651da6c757c6f66203873cbefa93c2b8185b66453088ce7505
                024486ee19a1ff8ad396781b51349e199266ad59b291838b90a998641a8afa810d294118263104dba8714a26b39665ae45c0
                568b52289fa40262621fbf355c5bd001385a217e4a04eccd3ec55a0ba0ac4dda5f24efd598f89a2d4ab6e85240cbdc63528c
                ca47aec686f884d269a3d02d676cba56d13c5346d40c3395942adab33300015507ad2e6c39326e5740468e7dee5bfdef18b4
                dee08ee065
                """,
            ),
        )

    const val POW_BITS = 17
    const val POW_CHALLENGE =
        "Xk3vAHgPBb8Yc8ay5XgSuG1293o5YxzleL7Dytg5h_8AAAAA" +
            "aSzbrK4JVhHm3iFs_ZTyR7yKWTMOJNJ_4zkzqljsilljMr9q"
    val powSolution = hex("0000000000020f52")
}
