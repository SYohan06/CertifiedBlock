//:::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
//::                                                                         ::
//::     Antonio Manuel Rodrigues Manso                                      ::
//::                                                                         ::
//::     I N S T I T U T O    P O L I T E C N I C O   D E   T O M A R        ::
//::     Escola Superior de Tecnologia de Tomar                              ::
//::     e-mail: manso@ipt.pt                                                ::
//::     url   : http://orion.ipt.pt/~manso                                  ::
//::                                                                         ::
//::     This software was build with the purpose of investigate and         ::
//::     learning.                                                           ::
//::                                                                         ::
//::                                                               (c)2026   ::
//:::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
//////////////////////////////////////////////////////////////////////////////


package digitalID.core;

import java.io.Serializable;

/**
 * Created on 11/11/2026, 18:03:04
 * @author IPT - computer
 * @version 1.0
 */
public class DigitalID implements Serializable{
    
    private final String name;
    private final String publicKey;
    private final String signature;

    public DigitalID(String name, String publicKey, String signature) {
        this.name = name;
        this.publicKey = publicKey;
        this.signature =signature;
    }

    @Override
    public String toString() {
        return "DigitalID{" + "name=" + name + "\n publicKey=" + publicKey + "\n signature=" + signature + '}';
    }

    
    
    
    
    

//::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
    private static final long serialVersionUID = 202611111803L;

    public String getName() {
        return name;
    }

    public String getPublicKey() {
        return publicKey;
    }
    //:::::::::::::::::::::::::::  Copyright(c) M@nso  2026  :::::::::::::::::::
    ///////////////////////////////////////////////////////////////////////////
}
