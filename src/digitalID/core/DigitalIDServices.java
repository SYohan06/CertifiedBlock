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

import core.Block;
import core.BlockChain;
import java.security.PublicKey;
import utils.Conversion;

/**
 * Created on 11/11/2026, 18:38:31
 * @author IPT - computer
 * @version 1.0
 */
public class DigitalIDServices {
    
    public static PublicKey getPublicKey(String name, BlockChain blockchain){
        for( Block b : blockchain.getChain()){
            try {
                DigitalID id = (DigitalID) Conversion.stringToObject(b.getData());
                //é um registo de Digital ID
                if( id.getName().equalsIgnoreCase(name))
                    return  (PublicKey) Conversion.stringToObject(id.getPublicKey());
            } catch (Exception e) {
            }
        }
        return null;
        
    }

//::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
    private static final long serialVersionUID = 202611111838L;
    //:::::::::::::::::::::::::::  Copyright(c) M@nso  2026  :::::::::::::::::::
    ///////////////////////////////////////////////////////////////////////////
}
